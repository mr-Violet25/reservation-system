"""Facebook scraper for resort comments and photos.

WARNING: Facebook has strict anti-scraping measures and scraping may violate
their Terms of Service. Use only with explicit permission or via the official
Facebook Graph API. This module provides a cautious, login-assisted skeleton
that requires a manual login session (cookies) to function.
"""

from __future__ import annotations

from typing import Any

from .base import Review, random_delay, save_reviews, load_existing_reviews, launch_browser, close_browser


class FacebookScraper:
    """Cautious Facebook scraper for public resort page comments/photos.

    Requires an authenticated browser context (manual login once, then reuse
    stored cookies). Public pages without login are heavily rate-limited.
    """

    def __init__(self, page_url: str, resort_name: str = "Resort") -> None:
        self.page_url = page_url
        self.resort_name = resort_name
        self.source = "facebook"

    def scrape_comments(self, max_scrolls: int = 5) -> list[dict[str, Any]]:
        """Scroll a Facebook page and scrape visible post comments.

        Returns collected reviews/dicts. Does NOT persist by itself; call
        save_reviews() externally if needed.
        """
        reviews = load_existing_reviews()
        seen_keys = {
            (r.get("source"), r.get("author"), r.get("date"), r.get("text", "")[:80])
            for r in reviews
        }

        p, browser, context = launch_browser(headless=False)
        try:
            page = context.new_page()
            print(f"[Facebook] Opening {self.page_url}")
            page.goto(self.page_url, wait_until="domcontentloaded", timeout=60000)
            random_delay(5, 8)

            # Prompt the user to log in manually if needed
            print("[Facebook] If a login screen appears, log in manually now, then press Enter here...")
            try:
                input("> ")
            except EOFError:
                pass

            for i in range(max_scrolls):
                print(f"[Facebook] Scroll {i + 1}/{max_scrolls}")
                page.evaluate("window.scrollTo(0, document.body.scrollHeight)")
                random_delay(3, 5)

                # Facebook markup changes frequently; these are best-effort selectors
                post_blocks = page.query_selector_all(
                    "[role='article'], .userContent, [class*='post']"
                )

                for block in post_blocks:
                    try:
                        author_el = block.query_selector(
                            "a[class*='profile'], span[class*='author'], strong"
                        )
                        author = author_el.inner_text().strip() if author_el else "Anonymous"

                        text_el = block.query_selector(
                            "[dir='auto'], .userContent, [class*='text']"
                        )
                        text = text_el.inner_text().strip() if text_el else ""

                        if not text:
                            continue

                        key = (self.source, author, "", text[:80])
                        if key in seen_keys:
                            continue

                        reviews.append(Review(
                            source=self.source,
                            resort_name=self.resort_name,
                            author=author,
                            rating=None,
                            text=text,
                            date="",
                            language="en",
                            review_url=self.page_url,
                            scraped_at="",
                        ).to_dict())
                        seen_keys.add(key)
                    except Exception as exc:  # noqa: BLE001
                        print(f"[WARN] Failed to parse a Facebook post: {exc}")

        finally:
            close_browser(p, browser)

        save_reviews(reviews)
        print(f"[Facebook] Total comments saved: {len(reviews)}")
        return reviews
