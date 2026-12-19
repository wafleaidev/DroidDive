"""DroidDive server relay.

Thin HTTPS relay between the Android client and NVIDIA NIM.
No inference runs here. The NIM API key lives in the NIM_API_KEY env var
on this host only — never in the APK, never logged.
"""

import os
import json
import logging
from typing import Any, Dict, Optional

import httpx
from fastapi import FastAPI, HTTPException
from pydantic import BaseModel

logging.basicConfig(level=logging.INFO)
log = logging.getLogger("droiddive")

app = FastAPI(title="DroidDive Relay")

NIM_API_KEY = os.getenv("NIM_API_KEY")
if not NIM_API_KEY:
    log.warning("NIM_API_KEY not set — relay will fail until configured")

NIM_CHAT_URL = "https://integrate.api.nvidia.com/v1/chat/completions"
# Fast, cheap text model for UI-tree planning. Swap for a VLM via NIM when
# the accessibility tree is insufficient.
PLANNER_MODEL = os.getenv("DIVEDIVE_PLANNER_MODEL", "nvidia/nemotron-3.5-lightning-30b-a3b")


class ActRequest(BaseModel):
    text: str
    ui_tree: str  # serialized accessibility tree, text-only
    timestamp: Optional[str] = None


class ActResponse(BaseModel):
    action: str  # tap | type | open | scroll | wait | confirm
    target: Optional[str] = None  # node id / description / package
    value: Optional[str] = None  # text to type
    confirm_required: bool = False
    speak: str  # what TTS should say on the phone


SYSTEM_PROMPT = """You are DroidDive, a phone agent running on Android 17.
You receive the user's spoken request and the current screen's accessibility
tree (structured text: node id, role, label, bounds, clickable, focused).
Reply with exactly ONE atomic action as JSON, nothing else.

Available actions:
- {"action":"open","target":"<package name or app label>"} — launch an app
- {"action":"tap","target":"<node description or id>"} — tap a UI element
- {"action":"type","target":"<node id>","value":"<text>"} — type into a field
- {"action":"scroll","target":"<node id>"} — scroll a container
- {"action":"wait"} — do nothing, observe
- {"action":"confirm","target":"<what is being confirmed>"} — irreversible act

Safety: if the action sends, deletes, pays, or enters a password, use
action:"confirm" and set confirm_required:true. The phone will speak the
confirmation aloud and wait for the user to say yes/no.

Output ONLY the JSON object. No markdown, no explanation."""


@app.post("/act", response_model=ActResponse)
async def act(req: ActRequest) -> ActResponse:
    if not NIM_API_KEY:
        raise HTTPException(status_code=500, detail="NIM_API_KEY not configured")

    user_prompt = (
        f"USER REQUEST: {req.text}\n"
        f"TIMESTAMP: {req.timestamp or 'unknown'}\n"
        f"ACCESSIBILITY TREE:\n{req.ui_tree}\n"
    )

    payload: Dict[str, Any] = {
        "model": PLANNER_MODEL,
        "messages": [
            {"role": "system", "content": SYSTEM_PROMPT},
            {"role": "user", "content": user_prompt},
        ],
        "temperature": 0.1,
        "max_tokens": 600,
        "stream": False,
    }

    async with httpx.AsyncClient(timeout=60.0) as client:
        try:
            resp = await client.post(
                NIM_CHAT_URL,
                headers={
                    "Authorization": f"Bearer {NIM_API_KEY}",
                    "Accept": "application/json",
                    "Content-Type": "application/json",
                },
                json=payload,
            )
            resp.raise_for_status()
        except httpx.HTTPStatusError as exc:
            log.error("NIM API error: %s %s", exc.response.status_code, exc.response.text[:500])
            raise HTTPException(status_code=502, detail="NIM API error")
        except httpx.RequestError as exc:
            log.error("NIM API request failed: %s", exc)
            raise HTTPException(status_code=502, detail="NIM API unreachable")

    data = resp.json()
    message = data.get("choices", [{}])[0].get("message", {})
    content = message.get("content") or ""
    # Nemotron thinking models put output in reasoning_content.
    if not content.strip():
        content = message.get("reasoning_content", "") or ""

    # NIM may wrap JSON in markdown; strip it crudely.
    content = content.strip()
    if content.startswith("```"):
        content = content.split("```", 2)[-1]
        if content.startswith("json"):
            content = content[4:].strip()

    # Extract the LAST flat JSON object from the text (the reasoning model
    # outputs its thinking first, then the answer; earlier JSON-like text is
    # from the system prompt examples).
    import re

    flat = re.findall(r"\{[^{}]*\}", content)
    if flat:
        content = flat[-1]

    try:
        parsed = json.loads(content)
    except json.JSONDecodeError:
        log.warning("NIM returned non-JSON: %s", content[:200])
        parsed = {
            "action": "wait",
            "speak": "I didn't understand that screen. Try again.",
        }

    return ActResponse(
        action=parsed.get("action", "wait"),
        target=parsed.get("target"),
        value=parsed.get("value"),
        confirm_required=bool(parsed.get("confirm_required", False)),
        speak=parsed.get("speak", "Done."),
    )


@app.get("/health")
async def health() -> Dict[str, str]:
    return {"status": "ok", "nim_configured": "yes" if NIM_API_KEY else "no"}
