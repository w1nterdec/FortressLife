"""Auth dependency + the user-scoping rule.

Every business endpoint must depend on ``get_current_user`` and filter
by ``current_user.id``. No business query may run without a user_id
filter — this is enforced by the query helper below.
"""
import jwt
from fastapi import Depends, HTTPException, status
from fastapi.security import HTTPAuthorizationCredentials, HTTPBearer
from sqlalchemy.orm import Session

from .config import settings
from .database import SessionLocal, get_db
from .models import User
from .security import ACCESS, decode_token

bearer_scheme = HTTPBearer(auto_error=False)


def get_current_user(
    credentials: HTTPAuthorizationCredentials | None = Depends(bearer_scheme),
    db: Session = Depends(get_db),
) -> User:
    if credentials is None:
        raise HTTPException(status_code=status.HTTP_401_UNAUTHORIZED, detail="missing access token")
    try:
        payload = decode_token(credentials.credentials, ACCESS)
    except jwt.PyJWTError:
        raise HTTPException(status_code=status.HTTP_401_UNAUTHORIZED, detail="invalid or expired token")
    user = db.query(User).filter(User.id == payload["sub"]).first()
    if user is None:
        raise HTTPException(status_code=status.HTTP_401_UNAUTHORIZED, detail="user not found")
    return user


def scoped_query(db: Session, model, user_id: str):
    """Business queries go through here so user_id filtering is never forgotten."""
    return db.query(model).filter(model.user_id == user_id)


def is_admin(user: User) -> bool:
    """Admin = the user's email is listed in ADMIN_EMAILS (env).

    There is no separate admin role or API key; ADMIN_EMAILS is the
    single mechanism, documented in .env.example. Empty ADMIN_EMAILS
    means nobody can publish.
    """
    return user.email.lower() in settings.admin_email_set


def require_admin(current_user: User = Depends(get_current_user)) -> User:
    if not is_admin(current_user):
        raise HTTPException(status_code=status.HTTP_403_FORBIDDEN,
                            detail="admin only: your email is not listed in ADMIN_EMAILS")
    return current_user


def get_session_factory():
    """Session factory for code that must open its own session."""
    return SessionLocal
