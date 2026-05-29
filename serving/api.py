import os
from pathlib import Path as FilePath
from typing import List, Optional

from contextlib import asynccontextmanager
from functools import lru_cache

from fastapi import FastAPI, HTTPException, Path, Query
from fastapi.middleware.cors import CORSMiddleware
from pydantic import BaseModel, Field

from serving.examples import get_test_example_detail, list_test_example_summaries
from serving.predictor import GCANServingPredictor


DEFAULT_ARTIFACT_PATH = "artifacts/fixed_split_run_01_serving.pt"


class UserPayload(BaseModel):
    screen_name: Optional[str] = None
    name: Optional[str] = None
    description: Optional[str] = None
    followers_count: int = 0
    friends_count: int = 0
    statuses_count: int = 0
    verified: bool = False
    geo_enabled: bool = False
    created_at: Optional[str] = None


class PostPayload(BaseModel):
    id_str: Optional[str] = None
    id: Optional[str] = None
    text: str = ""
    created_at: Optional[str] = None
    in_reply_to_status_id_str: Optional[str] = None
    in_reply_to_status_id: Optional[str] = None
    user: Optional[UserPayload] = None


class PredictionRequest(BaseModel):
    event_id: Optional[str] = None
    source_post: Optional[PostPayload] = None
    propagation_posts: List[PostPayload] = Field(default_factory=list)
    posts: List[PostPayload] = Field(default_factory=list)
    top_k: int = 8
    model_language: Optional[str] = None
    artifact_path: Optional[str] = None
    dataset_key: Optional[str] = None


class BatchPredictionRequest(BaseModel):
    items: List[PredictionRequest]
    top_k: int = 8
    include_explanation: bool = False
    artifact_path: Optional[str] = None
    model_language: Optional[str] = None
    dataset_key: Optional[str] = None


class AdminSwitchArtifactRequest(BaseModel):
    artifact_path: str = Field(min_length=1)


def build_predictor(artifact_path: Optional[str] = None):
    resolved_artifact_path = artifact_path or os.getenv("GCAN_ARTIFACT_PATH", DEFAULT_ARTIFACT_PATH)
    requested_path = FilePath(resolved_artifact_path).expanduser()
    if not requested_path.is_absolute():
        requested_path = FilePath.cwd() / requested_path
    artifact_path = str(requested_path.resolve())
    return GCANServingPredictor(artifact_path)


@lru_cache(maxsize=8)
def get_predictor_by_path(artifact_path: str):
    return build_predictor(artifact_path)


@lru_cache(maxsize=1)
def get_default_predictor():
    return build_predictor(os.getenv("GCAN_ARTIFACT_PATH", DEFAULT_ARTIFACT_PATH))


def resolve_predictor(artifact_path: Optional[str] = None):
    if artifact_path:
        return get_predictor_by_path(artifact_path)
    return get_default_predictor()


@asynccontextmanager
async def lifespan(_: FastAPI):
    get_default_predictor()
    yield


app = FastAPI(
    title="GCAN Fake News Detection Service",
    version="1.0.0",
    description="GCAN-based fake news detection service with propagation-path explainability.",
    lifespan=lifespan,
)

app.add_middleware(
    CORSMiddleware,
    allow_origins=[
        "http://127.0.0.1:5173",
        "http://localhost:5173",
        "http://127.0.0.1:4173",
        "http://localhost:4173",
        "http://127.0.0.1:8080",
        "http://localhost:8080",
    ],
    allow_credentials=True,
    allow_methods=["*"],
    allow_headers=["*"],
)


@app.get("/api/model/health")
def health(artifact_path: Optional[str] = Query(default=None)):
    predictor = resolve_predictor(artifact_path)
    return {
        "status": "ok",
        "artifact_path": predictor.artifact_path,
        "model_language": predictor.metadata.get("model_language", "en"),
        "dataset_name": predictor.metadata.get("dataset_name"),
        "source_length": predictor.config["source_length"],
        "user_length": predictor.config["user_length"],
        "text_encoder_type": predictor.config.get("text_encoder_type"),
        "graph_mode": predictor.config.get("graph_mode"),
    }


@app.get("/api/model/version")
def version(artifact_path: Optional[str] = Query(default=None)):
    predictor = resolve_predictor(artifact_path)
    return {
        "service": "gcan-serving",
        "artifact_path": predictor.artifact_path,
        "model_language": predictor.metadata.get("model_language", "en"),
        "dataset_name": predictor.metadata.get("dataset_name"),
        "config": predictor.config,
    }


@app.post("/api/model/admin/switch")
def switch_artifact(request: AdminSwitchArtifactRequest):
    requested_path = FilePath(request.artifact_path).expanduser()
    if not requested_path.is_absolute():
        requested_path = FilePath.cwd() / requested_path
    artifact_path = str(requested_path.resolve())

    if not requested_path.exists():
        raise HTTPException(status_code=400, detail=f"Artifact file does not exist: {artifact_path}")

    try:
        predictor = build_predictor(artifact_path)
    except Exception as exc:
        raise HTTPException(status_code=400, detail=f"Failed to load artifact: {exc}") from exc

    os.environ["GCAN_ARTIFACT_PATH"] = predictor.artifact_path
    get_default_predictor.cache_clear()
    get_predictor_by_path.cache_clear()

    return {
        "service": "gcan-serving",
        "artifact_path": predictor.artifact_path,
        "model_language": predictor.metadata.get("model_language", "en"),
        "dataset_name": predictor.metadata.get("dataset_name"),
        "config": predictor.config,
    }


@app.get("/api/model/examples/test")
def list_test_examples(
    language: Optional[str] = Query(default=None),
    dataset_key: Optional[str] = Query(default=None),
):
    items = list_test_example_summaries(language=language, dataset_key=dataset_key)
    resolved_language = None
    if items:
        resolved_language = items[0].get("model_language")
    if not resolved_language:
        resolved_language = (language or "en").strip().lower()
    return {
        "dataset": dataset_key or (language or "en"),
        "language": resolved_language,
        "count": len(items),
        "items": items,
    }


@app.get("/api/model/examples/test/{index}")
def get_test_example(
    index: int = Path(ge=0),
    language: Optional[str] = Query(default=None),
    dataset_key: Optional[str] = Query(default=None),
):
    try:
        return get_test_example_detail(index, language=language, dataset_key=dataset_key)
    except IndexError as exc:
        raise HTTPException(status_code=404, detail=f"Test example not found: {index}") from exc


@app.post("/api/model/predict")
def predict(request: PredictionRequest):
    predictor = resolve_predictor(request.artifact_path)
    try:
        return predictor.predict(request.model_dump(), include_explanation=False, top_k=request.top_k)
    except ValueError as exc:
        raise HTTPException(status_code=400, detail=str(exc)) from exc
    except Exception as exc:
        raise HTTPException(status_code=500, detail=f"Prediction failed: {exc}") from exc


@app.post("/api/model/explain")
def explain(request: PredictionRequest):
    predictor = resolve_predictor(request.artifact_path)
    try:
        return predictor.predict(request.model_dump(), include_explanation=True, top_k=request.top_k)
    except ValueError as exc:
        raise HTTPException(status_code=400, detail=str(exc)) from exc
    except Exception as exc:
        raise HTTPException(status_code=500, detail=f"Explain failed: {exc}") from exc


@app.post("/api/model/predict/batch")
def predict_batch(request: BatchPredictionRequest):
    predictor = resolve_predictor(request.artifact_path)
    try:
        payloads = [item.model_dump() for item in request.items]
        return {
            "count": len(payloads),
            "results": predictor.predict_batch(
                payloads,
                include_explanation=request.include_explanation,
                top_k=request.top_k,
            ),
        }
    except ValueError as exc:
        raise HTTPException(status_code=400, detail=str(exc)) from exc
    except Exception as exc:
        raise HTTPException(status_code=500, detail=f"Batch prediction failed: {exc}") from exc
