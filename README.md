# Fake News Detection System

This project is a graduation design implementation of a fake news detection
system based on propagation-structure modeling. It combines a PyTorch GCAN-style
model service, a Spring Boot backend, and a Vue frontend.

## Modules

- `main.py`: training and fixed-split evaluation entry point.
- `model/`: GCAN-style neural network implementation.
- `data/`: preprocessing, dataset loading, and propagation graph construction.
- `serving/`: FastAPI model service for prediction, explanation, batch
  prediction, examples, and artifact switching.
- `scripts/`: model artifact export and dataset preparation utilities.
- `java-backend/`: Spring Boot gateway with authentication, detection history,
  manual review, model version management, and administrator training flows.
- `frontend-vue/`: Vue 3 + Vite user interface.

## Files intentionally not included

The repository does not include local dependency folders, generated outputs,
datasets, model checkpoints, or serving artifacts:

- `.venv/`
- `.m2repo/`, `java-backend/.m2/`, `java-backend/.m2repo/`
- `frontend-vue/node_modules/`, `frontend-vue/dist/`
- `java-backend/target/`
- `project-data/`
- `checkpoints/`
- `reports/`
- `artifacts/*.pt`
- `runtime-logs/`

To run inference, place an exported serving artifact at
`artifacts/fixed_split_run_01_serving.pt`, or set `GCAN_ARTIFACT_PATH` to another
artifact path.

## Basic startup

Install Python dependencies:

```powershell
.\.venv\Scripts\python.exe -m pip install -r requirements-service.txt
```

Start the Python model service:

```powershell
$env:GCAN_ARTIFACT_PATH="artifacts/fixed_split_run_01_serving.pt"
.\.venv\Scripts\python.exe -m uvicorn serving.api:app --host 127.0.0.1 --port 8000
```

Start the Java backend:

```powershell
cd java-backend
mvn "-Dmaven.repo.local=..\.m2repo" -s mvn-settings.xml spring-boot:run
```

Start the Vue frontend:

```powershell
cd frontend-vue
npm install
npm run dev
```

## GCAN attribution

This project uses GCAN-related ideas and source-code structure as the foundation
for graduation design development. See `NOTICE.md` for attribution and usage
notes.
