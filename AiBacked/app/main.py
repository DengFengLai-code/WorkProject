import json
import os
from typing import Any, Dict, Literal

import httpx
from dotenv import load_dotenv
from fastapi import FastAPI, HTTPException, status
from pydantic import BaseModel, Field

load_dotenv()

app = FastAPI(title="Daily Report AI Analysis Service", version="1.0.0")


class AnalysisRequest(BaseModel):
    scope: Literal["overall", "individual"]
    data: Dict[str, Any] = Field(default_factory=dict)


class AnalysisResponse(BaseModel):
    content: str
    model: str


def system_prompt(scope: str) -> str:
    if scope == "overall":
        return """You are a sales-team performance analyst. Use only the supplied daily-report data.
Write a 180-260 Chinese-character overall evaluation in Simplified Chinese.
Use exactly these three short section titles: 整体表现, 杰出表现, 推荐.
Cover submitted reports and work volume; name one or two strong performers only when supported by their data,
and say why with concrete figures. Give one or two practical recommendations. Never invent data, do not exaggerate,
and do not output a Markdown table."""
    return """You are a sales-team performance analyst. Use only the supplied five-day report data for one employee.
Write a 150-220 Chinese-character individual evaluation in Simplified Chinese.
Use exactly these three short section titles: 近五天趋势, 优点, 下一步建议.
Describe submission/work-volume changes, explain data-supported strengths, and give one or two practical recommendations.
Never invent data, do not exaggerate, and do not output a Markdown table."""

# 测试接口
@app.get("/health")
async def health() -> Dict[str, Any]:
    return {
        "status": "ok",
        "deepseekConfigured": bool(os.getenv("DEEPSEEK_API_KEY", "").strip()),
    }


@app.post("/v1/analyse", response_model=AnalysisResponse)
async def analyse(request: AnalysisRequest) -> AnalysisResponse:
    api_key = os.getenv("DEEPSEEK_API_KEY", "").strip()
    if not api_key:
        raise HTTPException(status_code=status.HTTP_503_SERVICE_UNAVAILABLE, detail="DEEPSEEK_API_KEY is not configured")

    model = os.getenv("DEEPSEEK_MODEL", "deepseek-chat").strip()
    base_url = os.getenv("DEEPSEEK_BASE_URL", "https://api.deepseek.com").rstrip("/")
    payload = {
        "model": model,
        "temperature": 0.35,
        "max_tokens": 700,
        "messages": [
            {"role": "system", "content": system_prompt(request.scope)},
            {"role": "user", "content": "Daily report data:\n" + json.dumps(request.data, ensure_ascii=False, default=str, indent=2)},
        ],
    }
    try:
        async with httpx.AsyncClient(timeout=httpx.Timeout(45.0, connect=10.0)) as client:
            response = await client.post(
                base_url + "/chat/completions",
                headers={"Authorization": "Bearer " + api_key, "Content-Type": "application/json"},
                json=payload,
            )
            response.raise_for_status()
    except httpx.HTTPStatusError as error:
        raise HTTPException(
            status_code=status.HTTP_502_BAD_GATEWAY,
            detail="DeepSeek request failed: HTTP " + str(error.response.status_code),
        ) from error
    except httpx.HTTPError as error:
        raise HTTPException(status_code=status.HTTP_502_BAD_GATEWAY, detail="Could not connect to DeepSeek") from error

    try:
        content = response.json()["choices"][0]["message"]["content"].strip()
    except (KeyError, IndexError, TypeError, ValueError) as error:
        raise HTTPException(status_code=status.HTTP_502_BAD_GATEWAY, detail="Unexpected DeepSeek response") from error
    return AnalysisResponse(content=content, model=model)
