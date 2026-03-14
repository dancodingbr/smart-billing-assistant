"""Structured logging configuration using structlog."""

import logging
import sys

import structlog


def configure_logging() -> None:
    """Configure structlog for structured JSON output.

    Call once at application startup. Sets up:
    - JSON rendering for production
    - customer_id and session_id passthrough from bound loggers
    - Standard library logging integration
    """
    structlog.configure(
        processors=[
            structlog.contextvars.merge_contextvars,
            structlog.stdlib.add_log_level,
            structlog.processors.TimeStamper(fmt="iso"),
            structlog.processors.StackInfoRenderer(),
            structlog.processors.JSONRenderer(),
        ],
        wrapper_class=structlog.make_filtering_bound_logger(logging.INFO),
        context_class=dict,
        logger_factory=structlog.PrintLoggerFactory(file=sys.stdout),
        cache_logger_on_first_use=True,
    )

    logging.basicConfig(
        format="%(message)s",
        stream=sys.stdout,
        level=logging.INFO,
    )


def get_logger(**initial_values: str) -> structlog.BoundLogger:
    """Return a structlog logger pre-bound with the provided key-value pairs.

    Typical usage::

        log = get_logger(customer_id=customer_id, session_id=session_id)
        log.info("chat_request", message_length=len(message))
    """
    return structlog.get_logger().bind(**initial_values)
