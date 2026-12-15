"""Sandboxed on-device Python runner executed in the isolated :python process."""

import ast
import builtins
import ctypes
import io
import os
import shutil
import tempfile
import threading
import traceback

MAX_OUTPUT_CHARS = 32_768

BLOCKED_MODULES = frozenset({
    "android",
    "asyncio",
    "builtins",
    "ctypes",
    "_ctypes",
    "fcntl",
    "ftplib",
    "gc",
    "glob",
    "http",
    "imaplib",
    "importlib",
    "inspect",
    "_io",
    "_pyio",
    "java",
    "linecache",
    "logging",
    "multiprocessing",
    "_multiprocessing",
    "nt",
    "os",
    "pathlib",
    "pip",
    "poplib",
    "posix",
    "pty",
    "resource",
    "shutil",
    "signal",
    "smtplib",
    "socket",
    "_socket",
    "socketserver",
    "_sqlite3",
    "ssl",
    "_ssl",
    "subprocess",
    "sys",
    "tarfile",
    "telnetlib",
    "tempfile",
    "threading",
    "_thread",
    "urllib.error",
    "urllib.request",
    "urllib.robotparser",
    "venv",
    "webbrowser",
    "xmlrpc",
    "zipfile",
})


class _CappedWriter(io.StringIO):
    """StringIO that caps buffered output so runaway prints cannot exhaust memory."""

    def __init__(self, limit: int) -> None:
        super().__init__()
        self._limit = limit
        self._count = 0
        self.truncated = False

    def write(self, s: str) -> int:
        if not s:
            return 0
        remaining = self._limit - self._count
        if remaining <= 0:
            self.truncated = True
            return len(s)
        if len(s) > remaining:
            super().write(s[:remaining])
            self._count = self._limit
            self.truncated = True
            return len(s)
        super().write(s)
        self._count += len(s)
        return len(s)


def _is_blocked_module(name: str) -> bool:
    if name in BLOCKED_MODULES:
        return True
    root = name.split(".", 1)[0]
    if root in BLOCKED_MODULES:
        return True
    # Block Java/Android package namespaces exposed by Chaquopy's import hook.
    if root in ("com", "org", "androidx", "kotlin", "kotlinx", "javax"):
        return True
    return False


def _make_safe_import(safe_open, workdir: str):
    real_import = builtins.__import__
    root = os.path.realpath(workdir)

    def safe_import(name, globals=None, locals=None, fromlist=(), level=0):
        if _is_blocked_module(name):
            raise ImportError(f"Module '{name}' is not available in the on-device Python sandbox.")
        if fromlist:
            for item in fromlist:
                if _is_blocked_module(f"{name}.{item}"):
                    raise ImportError(
                        f"Module '{name}.{item}' is not available in the on-device Python sandbox."
                    )
        mod = real_import(name, globals, locals, fromlist, level)
        if name == "io" or name.startswith("io."):
            return _make_sandboxed_io(mod, safe_open)
        if name == "sqlite3" or name.startswith("sqlite3."):
            return _make_sandboxed_sqlite3(mod, root)
        return mod

    return safe_import


def _make_sandboxed_io(real_io, safe_open):
    """Exposes `io` helpers (StringIO, BytesIO, ...) while confining `io.open` to the scratch dir."""

    def safe_open_code(path):
        return safe_open(path, "rb")

    class _SandboxedIo:
        open = staticmethod(safe_open)
        open_code = staticmethod(safe_open_code)

        def __getattr__(self, item: str):
            if item in ("FileIO", "open", "open_code") or item.startswith("_"):
                raise PermissionError(f"io.{item} is restricted in the on-device Python sandbox.")
            return getattr(real_io, item)

    return _SandboxedIo()


def _make_sandboxed_sqlite3(real_sqlite3, root: str):
    """Allows in-memory or scratch-directory SQLite databases only (blocks ATTACH)."""
    SQLITE_ATTACH = 24
    SQLITE_OK = getattr(real_sqlite3, "SQLITE_OK", 0)
    SQLITE_DENY = getattr(real_sqlite3, "SQLITE_DENY", 1)

    def _authorizer(action_code, arg1, arg2, dbname, source):
        if action_code == SQLITE_ATTACH:
            return SQLITE_DENY
        return SQLITE_OK

    def safe_connect(database, *args, **kwargs):
        db_str = os.fspath(database)
        if isinstance(db_str, bytes):
            db_str = db_str.decode("utf-8", errors="strict")
        if db_str != ":memory:" and db_str != "":
            if kwargs.get("uri"):
                raise PermissionError("SQLite URI mode is not allowed in the sandbox.")
            resolved = os.path.realpath(
                db_str if os.path.isabs(db_str) else os.path.join(root, db_str)
            )
            if resolved != root and not resolved.startswith(root + os.sep):
                raise PermissionError("SQLite access outside the scratch directory is not allowed.")
            database = resolved
        conn = real_sqlite3.connect(database, *args, **kwargs)
        conn.set_authorizer(_authorizer)
        return conn

    class _SandboxedSqlite3:
        connect = staticmethod(safe_connect)

        def __getattr__(self, item: str):
            if item.startswith("_"):
                raise PermissionError(f"sqlite3.{item} is restricted in the on-device Python sandbox.")
            return getattr(real_sqlite3, item)

    return _SandboxedSqlite3()


def _make_safe_open(workdir: str):
    real_open = builtins.open
    root = os.path.realpath(workdir)

    def safe_open(file, mode="r", *args, **kwargs):
        if isinstance(file, int):
            raise PermissionError("Opening raw file descriptors is not allowed.")
        path = os.fspath(file)
        if isinstance(path, bytes):
            path = path.decode("utf-8", errors="strict")
        resolved = os.path.realpath(
            path if os.path.isabs(path) else os.path.join(root, path)
        )
        if resolved != root and not resolved.startswith(root + os.sep):
            raise PermissionError("File access outside the temporary scratch directory is not allowed.")
        return real_open(resolved, mode, *args, **kwargs)

    return safe_open


def _build_sandbox_builtins(workdir: str) -> dict:
    allowed = dict(vars(builtins))
    for banned in ("breakpoint", "exit", "help", "input", "quit"):
        allowed.pop(banned, None)
    safe_open = _make_safe_open(workdir)
    allowed["__import__"] = _make_safe_import(safe_open, workdir)
    allowed["open"] = safe_open
    return allowed


def _raise_in_thread(tid: int, exc_type: type) -> None:
    if tid <= 0:
        return
    ctypes.pythonapi.PyThreadState_SetAsyncExc(
        ctypes.c_ulong(tid),
        ctypes.py_object(exc_type),
    )


def _exec_with_last_expr(code: str, namespace: dict):
    """Runs `code`, returning the value of a trailing expression (REPL-style) if any."""
    tree = ast.parse(code, filename="<python>", mode="exec")
    if tree.body and isinstance(tree.body[-1], ast.Expr):
        last_expr = tree.body.pop()
        if tree.body:
            exec(compile(tree, "<python>", "exec"), namespace)
        expr_ast = ast.Expression(body=last_expr.value)
        ast.fix_missing_locations(expr_ast)
        return eval(compile(expr_ast, "<python>", "eval"), namespace)
    exec(compile(tree, "<python>", "exec"), namespace)
    return None


def python_version() -> str:
    import sys

    v = sys.version_info
    return f"{v.major}.{v.minor}.{v.micro}"


def execute(code: str, scratch_root: str, timeout_ms: int = 5000) -> str:
    """
    Executes `code` in a fresh scratch directory with a soft watchdog timeout.
    Returns formatted output (stdout, trailing expression result, or traceback).
    """
    os.makedirs(scratch_root, exist_ok=True)
    workdir = tempfile.mkdtemp(prefix="run_", dir=scratch_root)
    prev_cwd = None
    try:
        prev_cwd = os.getcwd()
    except OSError:
        prev_cwd = None

    stdout_buf = _CappedWriter(MAX_OUTPUT_CHARS)
    stderr_buf = _CappedWriter(MAX_OUTPUT_CHARS)
    timed_out = threading.Event()
    watchdog_lock = threading.Lock()
    finished = False
    worker_tid = threading.get_ident()

    def on_timeout() -> None:
        with watchdog_lock:
            if finished:
                return
            timed_out.set()
            _raise_in_thread(worker_tid, TimeoutError)

    timer = threading.Timer(max(0.1, timeout_ms / 1000.0), on_timeout)
    timer.daemon = True

    import sys

    old_stdout, old_stderr = sys.stdout, sys.stderr
    result_value = None
    error_text = ""

    try:
        os.chdir(workdir)
        sys.stdout = stdout_buf
        sys.stderr = stderr_buf
        namespace = {
            "__name__": "__main__",
            "__builtins__": _build_sandbox_builtins(workdir),
        }
        timer.start()
        result_value = _exec_with_last_expr(code, namespace)
    except TimeoutError:
        if timed_out.is_set():
            error_text = f"Execution timed out after {timeout_ms / 1000:.1f}s."
        else:
            error_text = traceback.format_exc().strip()
    except SyntaxError:
        error_text = traceback.format_exc(limit=0).strip()
    except Exception:
        tb = traceback.format_exc().strip()
        error_text = tb
    finally:
        with watchdog_lock:
            finished = True
            timer.cancel()
        sys.stdout = old_stdout
        sys.stderr = old_stderr
        if prev_cwd is not None:
            try:
                os.chdir(prev_cwd)
            except OSError:
                pass
        shutil.rmtree(workdir, ignore_errors=True)

    out = stdout_buf.getvalue().rstrip()
    err = stderr_buf.getvalue().rstrip()
    if stdout_buf.truncated:
        out += "\n... (output truncated)"
    if stderr_buf.truncated:
        err += "\n... (stderr truncated)"

    parts = []
    if out:
        parts.append(out)
    elif result_value is not None and not error_text:
        rendered = repr(result_value)
        if len(rendered) > MAX_OUTPUT_CHARS:
            rendered = rendered[:MAX_OUTPUT_CHARS] + "\n... (output truncated)"
        parts.append(rendered)
    if err:
        parts.append(err)
    if error_text:
        if len(error_text) > MAX_OUTPUT_CHARS:
            error_text = error_text[:MAX_OUTPUT_CHARS] + "\n... (error truncated)"
        parts.append(error_text)

    if not parts:
        return "(ran with no output)"
    return "\n\n".join(parts)
