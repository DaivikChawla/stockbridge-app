"""All database models. Importing this package registers every table on SQLModel.metadata."""
from app.models.tables import *  # noqa: F403
from app.models.tables import TENANT_MODELS  # noqa: F401
