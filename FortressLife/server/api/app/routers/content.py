"""Content bundle — Backend Phase 0.

Serves the app's own content.json (v1) verbatim, plus a version/hash
endpoint so a client can tell whether its bundled content is stale.
No new content is authored here; remote content authoring is Phase 1+.
"""
from fastapi import APIRouter, Depends

from ..content import bundle_info, load_bundle
from ..deps import get_current_user
from ..models import User

router = APIRouter(prefix="/content", tags=["content"])


@router.get("/version")
def content_version(current_user: User = Depends(get_current_user)):
    return bundle_info()


@router.get("/bundle")
def content_bundle(current_user: User = Depends(get_current_user)):
    return load_bundle()
