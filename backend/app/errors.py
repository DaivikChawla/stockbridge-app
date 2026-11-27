"""RFC 9457 problem+json errors with a stable `code` the clients can switch on."""
from __future__ import annotations

from typing import Any

from fastapi import FastAPI, Request
from fastapi.exceptions import RequestValidationError
from fastapi.responses import JSONResponse, Response
from pydantic import BaseModel
from starlette.exceptions import HTTPException as StarletteHTTPException

PROBLEM = "application/problem+json"


class Problem(BaseModel):
    type: str = "about:blank"
    title: str
    status: int
    code: str
    detail: str | None = None
    errors: list[dict[str, Any]] | None = None


class ApiError(Exception):
    def __init__(self, status: int, code: str, title: str, detail: str | None = None,
                 errors: list[dict[str, Any]] | None = None, headers: dict[str, str] | None = None) -> None:
        self.problem = Problem(status=status, code=code, title=title, detail=detail, errors=errors)
        self.headers = headers


def not_found(what: str = "resource") -> ApiError:
    """Also used for anything outside the caller's tenant or scope. The body is the same whatever `what` is,
    so a missing id, another shop's id and another distributor's id can't be told apart."""
    del what  # kept at call sites for readability only
    return ApiError(404, "not_found", "Not found")


def forbidden(detail: str = "Your role can't do this.") -> ApiError:
    return ApiError(403, "forbidden", "Not allowed", detail)


def unauthorized(code: str = "unauthorized", detail: str | None = None) -> ApiError:
    return ApiError(401, code, "Sign in again", detail, headers={"WWW-Authenticate": "Bearer"})


def _response(p: Problem, headers: dict[str, str] | None = None) -> JSONResponse:
    return JSONResponse(p.model_dump(exclude_none=True), status_code=p.status, media_type=PROBLEM, headers=headers)


def install(app: FastAPI) -> None:
    @app.exception_handler(ApiError)
    async def _api_error(_: Request, exc: ApiError) -> JSONResponse:
        return _response(exc.problem, exc.headers)

    from app.writes import IdempotentReplay

    @app.exception_handler(IdempotentReplay)
    async def _replay(_: Request, exc: IdempotentReplay) -> Response:
        return exc.response

    @app.exception_handler(RequestValidationError)
    async def _validation(_: Request, exc: RequestValidationError) -> JSONResponse:
        errors = [{"loc": list(e.get("loc", [])), "msg": e.get("msg", "")} for e in exc.errors()]
        return _response(Problem(status=422, code="validation_error", title="Check the request", errors=errors))

    @app.exception_handler(StarletteHTTPException)
    async def _http(_: Request, exc: StarletteHTTPException) -> JSONResponse:
        code = {404: "not_found", 405: "method_not_allowed"}.get(exc.status_code, "http_error")
        return _response(Problem(status=exc.status_code, code=code, title=str(exc.detail)))


# Shared OpenAPI response docs.
def responses(*codes: int) -> dict[int | str, dict[str, Any]]:
    return {c: {"model": Problem, "content": {PROBLEM: {}}, "description": _TEXT.get(c, "Error")} for c in codes}


_TEXT = {400: "Bad request", 401: "Not signed in", 403: "Role not allowed", 404: "Not found (or not yours)",
         409: "Conflict", 422: "Validation error", 429: "Too many requests", 501: "Not available", 503: "Temporarily unavailable"}
