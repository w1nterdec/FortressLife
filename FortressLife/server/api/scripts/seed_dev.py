"""Dev-only seed script: creates one clean test account.

Usage (inside the api container or a venv with DATABASE_URL set):
    python scripts/seed_dev.py
Creates dev@example.com / dev-password-123. Never run in production.
"""
import os
import sys

sys.path.insert(0, os.path.dirname(os.path.dirname(os.path.abspath(__file__))))

from app.database import SessionLocal
from app.models import User
from app.security import hash_password

EMAIL = "dev@example.com"
PASSWORD = "dev-password-123"


def main() -> None:
    db = SessionLocal()
    try:
        existing = db.query(User).filter(User.email == EMAIL).first()
        if existing:
            print(f"account already exists: {EMAIL} (id {existing.id})")
            return
        user = User(email=EMAIL, password_hash=hash_password(PASSWORD), nickname="Dev")
        db.add(user)
        db.commit()
        print(f"created dev account: {EMAIL} / {PASSWORD} (id {user.id})")
    finally:
        db.close()


if __name__ == "__main__":
    main()
