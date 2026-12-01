"""Booking.com scraper for resort reviews and photos."""

from __future__ import annotations

from typing import Any
from urllib.parse import urljoin

from bs4 import BeautifulSoup

from .base import Review, Photo, random_delay, save_reviews, load_existing_reviews, launch_browser, close_browser


class BookingScraper:
    """Scrape reviews and photos from a Booking.com property page."""

    def __init__(self, property_url: str, resort_name: str = "Resort") -> None:
        self.property_url = property_url
        self.resort_name = resort_name
        self.source = "booking.com"

    def _reviews_url(self) -> str:
        """Build the reviews page URL from the property URL."""
        if "?" in self.property_url:
            return self.property_url + "&tab=reviews"
        return self.property_url + "?tab=reviews"

    def scrape_reviews(self, max_pages: int = 3) -> list[dict[str, Any]]:
        """Scrape review text, rating, author, and date from Booking.com."""
        reviews = load_existing_reviews()
        seen_keys = {
            (r.get("source"), r.get("author"), r.get("date"), r.get("text", "")[:80])
            for r in reviews
        }

        p, browser, context = launch_browser(headless=False)
        try:
            page = context.new_page()
            url = self._reviews_url()
            print(f"[Booking] Opening {url}")
            page.goto(url, wait_until="domcontentloaded", timeout=60000)
            random_delay(3, 6)

            # Accept cookies if the banner appears
            try:
                page.click("button:has-text('Accept'), button:has-text('I accept'), [id*=accept]", timeout=5000)
            except Exception:
                pass

            for page_num in range(1, max_pages + 1):
                print(f"[Booking] Scraping review page {page_num}")
                random_delay(2, 4)

                # Scroll to load more reviews
                page.evaluate("window.scrollTo(0, document.body.scrollHeight)")
                random_delay(2, 3)

                soup = BeautifulSoup(page.content(), "lxml")
                review_blocks = soup.select("div[data-review-id], .c-review-block, .review_item")

                if not review_blocks:
                    # Fallback selector
                    review_blocks = soup.select(".review-card, [class*='review']")

                for block in review_blocks:
                    try:
                        author_el = block.select_one(".reviewer-name, .bui-review-card__author, [class*='author']")
                        author = author_el.get_text(strip=True) if author_el else "Anonymous"

                        rating_el = block.select_one(".review-score__number, [class*='score']")
                        rating = None
                        if rating_el:
                            try:
                                rating = float(rating_el.get_text(strip=True))
                            except ValueError:
                                rating = None

                        text_el = block.select_one(".review-text, .c-review__body, [class*='review-text']")
                        text = text_el.get_text(" ", strip=True) if text_el else ""

                        date_el = block.select_one(".review-date, [class*='date']")
                        date = date_el.get_text(strip=True) if date_el else ""

                        if not text and not author:
                            continue

                        key = (self.source, author, date, text[:80])
                        if key in seen_keys:
                            continue

                        review = Review(
                            source=self.source,
                            resort_name=self.resort_name,
                            author=author,
                            rating=rating,
                            text=text,
                            date=date,
                            language="en",
                            review_url=url,
                            scraped_at="",
                        )
                        reviews.append(review.to_dict())
                        seen_keys.add(key)
                    except Exception as exc:  # noqa: BLE001
                        print(f"[WARN] Failed to parse a review block: {exc}")

                # Try to click next page
                next_clicked = False
                for sel in ["button:has-text('Next')", "a:has-text('Next')", "[class*='next']"]:
                    try:
                        page.click(sel, timeout=5000)
                        next_clicked = True
                        random_delay(3, 5)
                        break
                    except Exception:
                        continue
                if not next_clicked:
                    print("[Booking] No more review pages found.")
                    break

        finally:
            close_browser(p, browser)

        save_reviews(reviews)
        print(f"[Booking] Total reviews saved: {len(reviews)}")
        return reviews

    def scrape_photos(self, max_photos: int = 20) -> list[dict[str, Any]]:
        """Scrape photo URLs from Booking.com and download them."""
        photos: list[dict[str, Any]] = []
        p, browser, context = launch_browser(headless=False)
        try:
            page = context.new_page()
            print(f"[Booking] Opening {self.property_url}")
            page.goto(self.property_url, wait_until="domcontentloaded", timeout=60000)
            random_delay(3, 6)

            # Try to open the photo gallery
            try:
                page.click("text=Photos, a:has-text('Photos'), [class*='photo']", timeout=8000)
                random_delay(2, 4)
            except Exception:
                pass

            soup = BeautifulSoup(page.content(), "lxml")
            # Booking.com photo images often have specific classes or data attributes
            img_tags = soup.select("img[src*='photo'], img[src*='max'], .photo-thumb img, [class*='photo'] img")

            seen_urls = set()
            count = 0
            for img in img_tags:
                if count >= max_photos:
                    break
                src = img.get("src") or img.get("data-src") or ""
                if not src or src in seen_urls:
                    continue
                # Convert to absolute URL
                abs_url = urljoin(self.property_url, src)
                seen_urls.add(abs_url)
                count += 1

                caption = img.get("alt") or ""
                local_path = ""
                # Use page.request to download with cookies
                local_path = self._download_with_page(page, abs_url)

                photos.append({
                    "source": self.source,
                    "resort_name": self.resort_name,
                    "url": abs_url,
                    "caption": caption,
                    "local_path": local_path,
                    "scraped_at": "",
                })
                random_delay(1, 2)

        finally:
            close_browser(p, browser)

        print(f"[Booking] Photos scraped: {len(photos)}")
        return photos

    @staticmethod
    def _download_with_page(page: Any, url: str) -> str:
        try:
            import os
            from pathlib import Path
            from .base import PHOTOS_DIR

            PHOTOS_DIR.mkdir(parents=True, exist_ok=True)
            filename = os.path.basename(url.split("?")[0]) or "photo.jpg"
            filename = "".join(c for c in filename if c.isalnum() or c in "._-")[:80]
            local_path = PHOTOS_DIR / filename

            response = page.request.get(url)
            if response.ok:
                local_path.write_bytes(response.body())
                return str(local_path)
        except Exception as exc:  # noqa: BLE001
            print(f"[WARN] Photo download failed {url}: {exc}")
        return ""
