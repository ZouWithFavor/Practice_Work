import sys


def build_missing_dependency_message(module_name):
    lines = [
        f"Missing Python dependency '{module_name}' in interpreter:",
        f"  {sys.executable}",
        "This project expects the virtual environment under `.venv`.",
        "Install dependencies with:",
        r"  .\.venv\Scripts\python.exe -m pip install -r requirements-service.txt",
        "Then run the project with the same interpreter, for example:",
        r"  .\.venv\Scripts\python.exe main.py",
        r"  .\.venv\Scripts\python.exe -m uvicorn serving.api:app --host 127.0.0.1 --port 8000",
    ]
    return "\n".join(lines)
