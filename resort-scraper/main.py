"""Entry point to scrape reviews and photos from Booking.com, Agoda, and Facebook."""

from __future__ import annotations

from scraper.base import ensure_dirs
from scraper.booking import BookingScraper
from scraper.agoda import AgodaScraper
from scraper.facebook import FacebookScraper


# ---------------------------------------------------------------------------
# CONFIGURATION: replace these URLs with your actual resort pages
# ---------------------------------------------------------------------------
RESORT_NAME = "My Resort"

BOOKING_URL = "https://www.booking.com/hotel/ph/sergi-39-s-resort-and.html?chal_t=1796086356598&force_referer=https%3A%2F%2Fwww.google.com%2F"
AGODA_URL = "https://www.agoda.com/sergi-s-resort-and-hotel/hotel/palompon-ph.html?cid=1844104&ds=elOreWga%2BfgSwQC3"
FACEBOOK_URL = "https://www.facebook.com/sergibeachresort/"


def main() -> None:
    ensure_dirs()

    # --- Booking.com ---
    print("=" * 60)
    print("Scraping Booking.com ...")
    booking = BookingScraper(BOOKING_URL, RESORT_NAME)
    booking.scrape_reviews(max_pages=3)
    booking.scrape_photos(max_photos=20)

    # --- Agoda ---
    print("=" * 60)
    print("Scraping Agoda ...")
    agoda = AgodaScraper(AGODA_URL, RESORT_NAME)
    agoda.scrape_reviews(max_pages=3)
    agoda.scrape_photos(max_photos=20)

    # --- Facebook ---
    print("=" * 60)
    print("Scraping Facebook ...")
    facebook = FacebookScraper(FACEBOOK_URL, RESORT_NAME)
    facebook.scrape_comments(max_scrolls=5)

    print("=" * 60)
    print("Done. Reviews saved to data/reviews.json")
    print("Photos saved to data/photos/")


if __name__ == "__main__":
    main()
