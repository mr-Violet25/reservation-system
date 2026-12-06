'use strict';

/**
 * Visual/browser audit of the public portal with the installed Chrome.
 * Run the portal first (`npm start`), then `node scripts/visual-audit.js`.
 * Screenshots land in logs/visual/; it makes no bookings (availability only).
 */
require('dotenv').config();
const fs = require('fs');
const path = require('path');
const { chromium } = require('playwright');
const pool = require('../src/db');

const BASE = process.env.SMOKE_BASE_URL || `http://127.0.0.1:${process.env.PORT || 3000}`;
const OUT = path.join(__dirname, '..', '..', 'logs', 'visual');
const findings = [];

function note(level, area, detail) {
  findings.push({ level, area, detail });
  console.log(`${level.padEnd(5)} ${area}: ${detail}`);
}

async function openPage(browser, viewport, label) {
  const context = await browser.newContext({ viewport });
  const page = await context.newPage();
  page.on('console', (msg) => {
    if (msg.type() === 'error') {
      note('ERROR', `${label} console`, msg.text());
    }
  });
  page.on('pageerror', (err) => note('ERROR', `${label} pageerror`, err.message));
  page.on('requestfailed', (req) => {
    note('ERROR', `${label} request`, `${req.url()} ${req.failure() && req.failure().errorText}`);
  });
  page.on('response', (res) => {
    if (res.status() >= 400) {
      note('ERROR', `${label} http`, `${res.status()} ${res.url()}`);
    }
  });
  return { page, context, label };
}

async function shot(page, name, options = {}) {
  const file = path.join(OUT, `${name}.png`);
  await page.screenshot({ path: file, ...options });
  return file;
}

async function layoutChecks(page, label) {
  const layout = await page.evaluate(() => {
    const doc = document.documentElement;
    const vw = window.innerWidth;
    const offenders = [];
    // Cards in a horizontal carousel and decorative layers deliberately sit outside
    // the viewport; only unexpected overflow should count as a finding.
    const inCarousel = (node) => {
      for (let parent = node.parentElement; parent && parent !== document.body;
        parent = parent.parentElement) {
        const overflowX = getComputedStyle(parent).overflowX;
        if (overflowX === 'auto' || overflowX === 'scroll') {
          return true;
        }
      }
      return false;
    };
    for (const el of document.querySelectorAll('body *')) {
      const rect = el.getBoundingClientRect();
      const style = getComputedStyle(el);
      if (style.display === 'none' || style.visibility === 'hidden' || rect.width === 0) {
        continue;
      }
      if (el.closest('[aria-hidden="true"]') || inCarousel(el)) {
        continue;
      }
      if (rect.right > vw + 1 || rect.left < -1) {
        offenders.push({
          tag: el.tagName.toLowerCase(),
          cls: (el.className || '').toString().slice(0, 60),
          left: Math.round(rect.left),
          right: Math.round(rect.right)
        });
      }
    }
    return {
      scrollWidth: doc.scrollWidth,
      clientWidth: doc.clientWidth,
      offenders: offenders.slice(0, 12)
    };
  });

  if (layout.scrollWidth > layout.clientWidth + 1) {
    note('ERROR', `${label} overflow`,
      `page scrolls sideways (${layout.scrollWidth}px in ${layout.clientWidth}px)`);
  } else {
    note('OK', `${label} overflow`, 'no horizontal scrolling');
  }
  if (layout.offenders.length) {
    note('WARN', `${label} off-screen`, JSON.stringify(layout.offenders));
  } else {
    note('OK', `${label} off-screen`, 'no element crosses the viewport edge');
  }
}

async function tapTargets(page, label) {
  const small = await page.evaluate(() => {
    const out = [];
    for (const el of document.querySelectorAll('a[href], button, input, select, textarea')) {
      const rect = el.getBoundingClientRect();
      const style = getComputedStyle(el);
      if (style.display === 'none' || style.visibility === 'hidden' || rect.width === 0) {
        continue;
      }
      if (rect.height < 24 || rect.width < 24) {
        out.push({
          tag: el.tagName.toLowerCase(),
          id: el.id || '',
          cls: (el.className || '').toString().slice(0, 40),
          w: Math.round(rect.width),
          h: Math.round(rect.height)
        });
      }
    }
    return out.slice(0, 12);
  });
  if (small.length) {
    note('WARN', `${label} tap targets`, JSON.stringify(small));
  } else {
    note('OK', `${label} tap targets`, 'all controls are at least 24x24');
  }
}

/** Proves the widget resumes the same conversation with its history after a reload. */
async function chatChecks(browser, viewport, label) {
  const { page, context } = await openPage(browser, viewport, `${label} chat`);
  await page.goto(BASE, { waitUntil: 'networkidle' });

  await page.click('#floating-chat');
  await page.waitForFunction(() => typeof chatCurrentConversationId === 'number', null, { timeout: 10000 });
  const firstId = await page.evaluate(() => chatCurrentConversationId);
  await page.waitForTimeout(400);
  await shot(page, `chat-open-${label}`);

  await page.fill('#chat-input', 'What time is check-in?');
  await page.press('#chat-input', 'Enter');
  await page.waitForFunction(
    () => [...document.querySelectorAll('.message.ai .message-bubble')].some((b) => /14:00/.test(b.textContent)),
    null, { timeout: 10000 }
  );
  await shot(page, `chat-reply-${label}`);

  await page.reload({ waitUntil: 'networkidle' });
  await page.click('#floating-chat');
  await page.waitForFunction(() => typeof chatCurrentConversationId === 'number', null, { timeout: 10000 });
  const resumedId = await page.evaluate(() => chatCurrentConversationId);
  const history = await page.evaluate(() => ({
    count: document.querySelectorAll('#chat-messages .message').length,
    hasCheckInAnswer: /14:00/.test(document.getElementById('chat-messages').textContent),
    hasWelcomeOnly: /welcome to Sergi/i.test(document.getElementById('chat-messages').textContent)
  }));
  await shot(page, `chat-reloaded-${label}`);

  if (resumedId === firstId) {
    note('OK', `${label} chat resume`, `same conversation #${resumedId} after reload`);
  } else {
    note('ERROR', `${label} chat resume`, `reload made a new conversation #${resumedId} (was #${firstId})`);
  }
  if (history.hasCheckInAnswer) {
    note('OK', `${label} chat history`, `${history.count} bubbles, earlier reply restored`);
  } else {
    note('ERROR', `${label} chat history`, `earlier reply missing (${history.count} bubbles)`);
  }

  const chatOverflow = await page.evaluate(() => {
    const panel = document.getElementById('chat-panel').getBoundingClientRect();
    return {
      left: Math.round(panel.left), right: Math.round(panel.right),
      top: Math.round(panel.top), bottom: Math.round(panel.bottom),
      vw: window.innerWidth, vh: window.innerHeight
    };
  });
  if (chatOverflow.left < -1 || chatOverflow.right > chatOverflow.vw + 1
      || chatOverflow.top < -1 || chatOverflow.bottom > chatOverflow.vh + 1) {
    note('ERROR', `${label} chat frame`, `panel outside the window: ${JSON.stringify(chatOverflow)}`);
  } else {
    note('OK', `${label} chat frame`, 'panel fits inside the window');
  }

  const conversationId = resumedId;
  await context.close();
  return conversationId;
}

/**
 * The hero "Check availability" button sits in the corner the closed chat panel
 * used to cover, so clicking it is the regression test for that overlay bug.
 * It now opens the availability dialog, whose search opens the booking dialog.
 */
async function heroCheck(browser, viewport, label) {
  const { page, context } = await openPage(browser, viewport, `${label} hero`);
  await page.goto(BASE, { waitUntil: 'networkidle' });
  await page.waitForTimeout(600);
  try {
    await page.click('.hero [data-availability-open]', { timeout: 5000 });
    await page.waitForSelector('#availability-modal.open', { timeout: 5000 });
    await page.click('.availability-submit', { timeout: 5000 });
  } catch (err) {
    note('ERROR', `${label} hero search`, `button not clickable: ${err.message.split('\n')[0]}`);
    await context.close();
    return;
  }
  await page.waitForSelector('#booking-modal.open', { timeout: 5000 }).catch(() => {});
  await page.waitForFunction(
    () => document.querySelectorAll('#room-options .room-option').length > 0,
    null, { timeout: 15000 }
  ).catch(() => {});
  const open = await page.evaluate(() => document.getElementById('booking-modal').classList.contains('open'));
  const count = await page.locator('#room-options .room-option').count();
  await shot(page, `hero-search-${label}`);
  note(open && count > 0 ? 'OK' : 'ERROR', `${label} hero search`,
    open ? `${count} rooms offered` : 'dialog did not open');
  await context.close();
}

async function bookingChecks(browser, viewport, label) {
  const { page, context } = await openPage(browser, viewport, `${label} booking`);
  await page.goto(BASE, { waitUntil: 'networkidle' });
  await page.waitForSelector('#room-grid .room-card');
  await page.click('#room-grid .room-card');
  await page.waitForSelector('#booking-modal.open');
  await page.waitForTimeout(500);
  await shot(page, `booking-dates-${label}`);

  const inDate = new Date();
  inDate.setDate(inDate.getDate() + 20);
  const outDate = new Date();
  outDate.setDate(outDate.getDate() + 22);
  const iso = (date) => `${date.getFullYear()}-${String(date.getMonth() + 1).padStart(2, '0')}-${String(date.getDate()).padStart(2, '0')}`;

  await page.fill('#check-in', iso(inDate));
  await page.fill('#check-out', iso(outDate));
  await page.click('#btn-check-availability');
  await page.waitForTimeout(1800);
  const roomOptions = await page.locator('#room-options .room-option').count();
  note(roomOptions > 0 ? 'OK' : 'ERROR', `${label} booking search`,
    roomOptions > 0 ? `${roomOptions} rooms offered` : 'no rooms returned');
  await shot(page, `booking-rooms-${label}`);

  const modal = await page.evaluate(() => {
    const box = document.getElementById('booking-modal').getBoundingClientRect();
    const content = document.querySelector('#booking-modal .modal-content').getBoundingClientRect();
    return {
      box: { w: Math.round(box.width), h: Math.round(box.height) },
      content: { left: Math.round(content.left), right: Math.round(content.right), top: Math.round(content.top), bottom: Math.round(content.bottom) },
      vw: window.innerWidth, vh: window.innerHeight,
      scrollable: document.documentElement.scrollHeight > window.innerHeight
    };
  });
  if (modal.content.left < -1 || modal.content.right > modal.vw + 1) {
    note('ERROR', `${label} booking frame`, `dialog wider than the window: ${JSON.stringify(modal)}`);
  } else if (modal.content.top < -1 || modal.content.bottom > modal.vh + 1) {
    note('WARN', `${label} booking frame`, `dialog taller than the window (scrolls): ${JSON.stringify(modal.content)}`);
  } else {
    note('OK', `${label} booking frame`, 'dialog fits inside the window');
  }

  // Close and confirm the page underneath is usable again.
  await page.click('#booking-close');
  await page.waitForTimeout(300);
  const closed = await page.evaluate(() => !document.getElementById('booking-modal').classList.contains('open'));
  note(closed ? 'OK' : 'ERROR', `${label} booking close`, closed ? 'dialog closes' : 'dialog stayed open');
  await context.close();
}

/** Accordion, gallery lightbox and the mobile menu are the other things guests click. */
async function interactionChecks(browser) {
  const { page, context } = await openPage(browser, { width: 1440, height: 900 }, 'desktop interactions');
  await page.goto(BASE, { waitUntil: 'networkidle' });
  await page.waitForTimeout(800);

  await page.locator('.faq-question').first().scrollIntoViewIfNeeded();
  await page.waitForTimeout(600);
  await page.click('.faq-question');
  await page.waitForTimeout(400);
  const faq = await page.evaluate(() => {
    const button = document.querySelector('.faq-question');
    const answer = document.getElementById(button.getAttribute('aria-controls'));
    return {
      expanded: button.getAttribute('aria-expanded'),
      visible: answer.getBoundingClientRect().height > 0
    };
  });
  await shot(page, 'interaction-faq-desktop');
  note(faq.expanded === 'true' && faq.visible ? 'OK' : 'ERROR', 'desktop FAQ', JSON.stringify(faq));

  await page.locator('#gallery-grid .gallery-item').first().scrollIntoViewIfNeeded();
  await page.waitForTimeout(500);
  await page.click('#gallery-grid .gallery-item');
  await page.waitForTimeout(600);
  const lightboxOpen = await page.evaluate(() => {
    const box = document.querySelector('.lightbox');
    return Boolean(box) && getComputedStyle(box).opacity === '1' && getComputedStyle(box).visibility !== 'hidden';
  });
  await shot(page, 'interaction-lightbox-desktop');
  note(lightboxOpen ? 'OK' : 'ERROR', 'desktop gallery lightbox',
    lightboxOpen ? 'opens on tile click' : 'did not open');
  if (lightboxOpen) {
    await page.click('.lightbox-close');
    await page.waitForTimeout(400);
    const lightboxClosed = await page.evaluate(() => {
      const box = document.querySelector('.lightbox');
      return !box || getComputedStyle(box).visibility === 'hidden';
    });
    note(lightboxClosed ? 'OK' : 'ERROR', 'desktop gallery lightbox close',
      lightboxClosed ? 'closes' : 'stayed open');
  }

  await context.close();
}

async function mobileNav(browser) {
  const { page, context } = await openPage(browser, { width: 390, height: 844 }, 'mobile nav');
  await page.goto(BASE, { waitUntil: 'networkidle' });
  await page.click('#nav-toggle');
  await page.waitForTimeout(500);
  await shot(page, 'nav-mobile');
  const nav = await page.evaluate(() => {
    const list = document.getElementById('nav-list');
    const rect = list.getBoundingClientRect();
    return {
      visible: getComputedStyle(list).display !== 'none' && rect.height > 0,
      links: [...list.querySelectorAll('a')].map((a) => a.textContent.trim()).filter(Boolean)
    };
  });
  note(nav.visible && nav.links.length >= 5 ? 'OK' : 'ERROR', 'mobile nav',
    nav.visible ? `${nav.links.length} links: ${nav.links.join(', ')}` : 'menu did not open');

  // Choosing a link has to close the overlay and move to that section.
  await page.click('#nav-list a[href="#rooms"]');
  await page.waitForTimeout(1200);
  const after = await page.evaluate(() => ({
    closed: !document.getElementById('main-nav').classList.contains('open'),
    expanded: document.getElementById('nav-toggle').getAttribute('aria-expanded'),
    scrollY: Math.round(window.scrollY)
  }));
  note(after.closed && after.expanded === 'false' && after.scrollY > 500 ? 'OK' : 'ERROR',
    'mobile nav link', JSON.stringify(after));
  await context.close();
}

(async () => {
  fs.mkdirSync(OUT, { recursive: true });
  const browser = await chromium.launch({ channel: 'chrome', headless: true });
  const conversations = [];

  try {
    /* Desktop, full page */
    const desktop = await openPage(browser, { width: 1440, height: 900 }, 'desktop');
    await desktop.page.goto(BASE, { waitUntil: 'networkidle' });
    await desktop.page.waitForTimeout(1200);
    await shot(desktop.page, 'home-desktop', { fullPage: false });
    await shot(desktop.page, 'home-desktop-full', { fullPage: true });
    await layoutChecks(desktop.page, 'desktop');
    await tapTargets(desktop.page, 'desktop');

    for (const id of ['about', 'rooms', 'gallery', 'dining', 'amenities', 'contact']) {
      await desktop.page.evaluate((section) => {
        document.getElementById(section).scrollIntoView({ block: 'start' });
      }, id);
      await desktop.page.waitForTimeout(400);
      await shot(desktop.page, `section-${id}-desktop`);
    }
    await desktop.context.close();

    /* Tablet */
    const tablet = await openPage(browser, { width: 834, height: 1112 }, 'tablet');
    await tablet.page.goto(BASE, { waitUntil: 'networkidle' });
    await tablet.page.waitForTimeout(900);
    await shot(tablet.page, 'home-tablet');
    await layoutChecks(tablet.page, 'tablet');
    await tablet.context.close();

    /* Mobile */
    const mobile = await openPage(browser, { width: 390, height: 844 }, 'mobile');
    await mobile.page.goto(BASE, { waitUntil: 'networkidle' });
    await mobile.page.waitForTimeout(900);
    await shot(mobile.page, 'home-mobile', { fullPage: false });
    await shot(mobile.page, 'home-mobile-full', { fullPage: true });
    await layoutChecks(mobile.page, 'mobile');
    await tapTargets(mobile.page, 'mobile');
    await mobile.context.close();

    await mobileNav(browser);
    await interactionChecks(browser);

    await heroCheck(browser, { width: 1440, height: 900 }, 'desktop');
    await heroCheck(browser, { width: 390, height: 844 }, 'mobile');

    conversations.push(await chatChecks(browser, { width: 1440, height: 900 }, 'desktop'));
    conversations.push(await chatChecks(browser, { width: 390, height: 844 }, 'mobile'));

    await bookingChecks(browser, { width: 1440, height: 900 }, 'desktop');
    await bookingChecks(browser, { width: 390, height: 844 }, 'mobile');
  } finally {
    await browser.close();
    for (const id of conversations) {
      await pool.query('DELETE FROM chat_messages WHERE conversation_id = ?', [id]).catch(() => {});
      await pool.query('DELETE FROM conversations WHERE id = ?', [id]).catch(() => {});
    }
    await pool.end();
  }

  const failed = findings.filter((f) => f.level === 'ERROR');
  const warned = findings.filter((f) => f.level === 'WARN');
  console.log(`\n${findings.length - failed.length - warned.length} OK, ${warned.length} warnings, ${failed.length} errors`);
  console.log('screenshots:', OUT);
  console.log('chat conversations created for the check:', conversations.join(', '));
  process.exit(failed.length === 0 ? 0 : 1);
})().catch((err) => {
  console.error('visual audit failed:', err.message);
  process.exit(1);
});
