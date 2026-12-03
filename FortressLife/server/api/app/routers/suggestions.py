"""Personalised suggestions — Backend Phase 1.

- GET /suggestions — up to 5 suggestions for the authenticated user,
  built by app.suggestions.build_suggestions from their latest
  GameSave + sync history. 404 when the user has no save yet — the
  server never invents a profile.
- POST /suggestions/feedback — record whether the user acted on or
  dismissed a suggestion (small table, for future tuning; no fake
  data is ever seeded).

Deterministic rules only; no LLM, no external API calls.
"""
import json
from datetime import datetime, timezone

from fastapi import APIRouter, Depends, HTTPException, status
from sqlalchemy.orm import Session

from ..database import get_db
from ..deps import get_current_user, scoped_query
from ..game_save import ZONE_IDS
from ..models import SuggestionFeedback, SyncHistory, User, UserSave
from ..schemas import (SuggestionFeedbackRequest, SuggestionFeedbackResponse,
                       SuggestionsResponse)
from ..suggestions import build_suggestions

router = APIRouter(prefix="/suggestions", tags=["suggestions"])


@router.get("", response_model=SuggestionsResponse)
def get_suggestions(current_user: User = Depends(get_current_user), db: Session = Depends(get_db)):
    save = scoped_query(db, UserSave, current_user.id).first()
    if save is None:
        raise HTTPException(
            status_code=status.HTTP_404_NOT_FOUND,
            detail="no save on server yet — sync a GameSave first; suggestions are built from your own data, never invented",
        )
    sync_count = scoped_query(db, SyncHistory, current_user.id).count()
    result = build_suggestions(json.loads(save.save_json), sync_count=sync_count)
    return SuggestionsResponse(**result)


@router.post("/feedback", response_model=SuggestionFeedbackResponse, status_code=status.HTTP_201_CREATED)
def post_feedback(payload: SuggestionFeedbackRequest,
                  current_user: User = Depends(get_current_user), db: Session = Depends(get_db)):
    if payload.outcome not in {"acted", "dismissed"}:
        raise HTTPException(status_code=status.HTTP_422_UNPROCESSABLE_ENTITY,
                            detail="outcome must be 'acted' or 'dismissed'")
    if payload.zone not in ZONE_IDS:
        raise HTTPException(status_code=status.HTTP_422_UNPROCESSABLE_ENTITY,
                            detail=f"unknown zone: {payload.zone!r}")
    row = SuggestionFeedback(
        user_id=current_user.id,
        suggestion_id=payload.suggestion_id,
        zone=payload.zone,
        outcome=payload.outcome,
        note=payload.note,
    )
    db.add(row)
    db.commit()
    db.refresh(row)
    return SuggestionFeedbackResponse(
        id=row.id, suggestion_id=row.suggestion_id, zone=row.zone,
        outcome=row.outcome, created_at=row.created_at.isoformat(),
    )
