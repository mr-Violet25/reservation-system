"""Shared base class and helpers for resort scrapers."""

from __future__ import annotations

import json
import os
import random
import time
from dataclasses import asdict, dataclass, field
from pathlib import Path
from typing import Any

from playwright.sync_api import sync_playwright, Browser, BrowserContext, Page


DATA_DIR = Path(__file__).resolve().parents[2] / "data"
PHOTOS_DIR = DATA_DIR / "photos"
REVIEWS_FILE = DATA_DIR / "reviews.json"


@dataclass
class Review:
    """A single review or comment scraped from a platform."""

    source: str          # e.g. "booking.com", "agoda", "facebook"
    resort_name: str
    author: str
    rating: float | None = None
    text: str = ""
    date: str = ""
    language: str = ""
    review_url: str = ""
    scraped_at: str = ""

    def to_dict(self) -> dict[str, Any]:
        return asdict(self)


@dataclass
class Photo:
    """A single photo scraped from a platform."""

    source: str
    resort_name: str
    url: str
    caption: str = ""
    local_path: str = ""
    scraped_at: str = ""

    def to_dict(self) -> dict[str, Any]:
        return asdict(self)


def utc_now() -> str:
    from datetime import datetime, timezone

    return datetime.now(timezone.utc).isoformat()


def random_delay(min_seconds: float = 2.0, max_seconds: float = 5.0) -> None:
    """Sleep for a random interval to mimic human browsing."""
    time.sleep(random.uniform(min_seconds, max_seconds))


def ensure_dirs() -> None:
    """Create data directories if they don't exist."""
    DATA_DIR.mkdir(parents=True, exist_ok=True)
    PHOTOS_DIR.mkdir(parents=True, exist_ok=True)


def load_existing_reviews() -> list[dict[str, Any]]:
    """Load previously scraped reviews so we can append without duplicates."""
    if not REVIEWS_FILE.exists():
        return []
    try:
        with REVIEWS_FILE.open("r", encoding="utf-8") as f:
            return json.load(f)
    except (json.JSONDecodeError, OSError):
        return []


def save_reviews(reviews: list[dict[str, Any]]) -> None:
    """Persist all reviews to JSON."""
    ensure_dirs()
    with REVIEWS_FILE.open("w", encoding="utf-8") as f:
        json.dump(reviews, f, ensure_ascii=False, indent=2)


def launch_browser(headless: bool = False) -> tuple[Any, Browser, BrowserContext]:
    """Launch a Playwright browser with a realistic user agent.

    Returns (playwright, browser, context).
    """
    p = sync_playwright().start()
    browser = p.chromium.launch(headless=headless, args=[
        "--disable-blink-features=AutomationControlled",
        "--no-sandbox",
        "--disable-setuid-sandbox",
    ])
    context = browser.new_context(
        viewport={"width": 1366, "height": 768},
        user_agent=(
            "Mozilla/5.0 (Windows NT 10.0; Win64; x64) "
            "AppleWebKit/537.36 (KHTML, like Gecko) "
            "Chrome/120.0.0.0 Safari/537.36"
        ),
        locale="en-US",
        timezone_id="Asia/Bangkok",
    )
    return p, browser, context


def close_browser(p: Any, browser: Browser) -> None:
    """Cleanly close browser and stop Playwright."""
    try:
        browser.close()
    finally:
        p.stop()


def download_photo(url: str, page: Page | None = None, subfolder: str = "") -> str:
    """Download a photo URL to the local photos folder. Returns local path or ""."""
    ensure_dirs()
    try:
        import requests  # imported here so base stays light if requests isn't pinned

        target_dir = PHOTOS_DIR / subfolder if subfolder else PHOTOS_DIR
        target_dir.mkdir(parents=True, exist_ok=True)

        filename = os.path.basename(url.split("?")[0]) or "photo.jpg"
        # sanitize filename
        filename = "".join(c for c in filename if c.isalnum() or c in "._-")[:80]
        local_path = target_dir / filename

        # Use Playwright's page context for cookies if available, else plain requests
        if page is not None:
            response = page.request.get(url)
            if response.ok:
                local_path.write_bytes(response.body())
                return str(local_path)
        else:
            resp = requests.get(url, timeout=20, headers={
                "User-Agent": (
                    "Mozilla/5.0 (Windows NT 10.0; Win64; x64) "
                    "AppleWebKit/537.36 (KHTML, like Gecko) "
                    "Chrome/120.0.0.0 Safari/537.36"
                )
            })
            if resp.status_code == 200:
                local_path.write_bytes(resp.content)
                return str(local_path)
    except Exception as exc:  # noqa: BLE001
        print(f"[WARN] Failed to download photo {url}: {exc}")
    return ""
