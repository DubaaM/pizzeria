'use strict';

const assert = require('node:assert/strict');
const fs = require('node:fs');
const path = require('node:path');
const test = require('node:test');
const vm = require('node:vm');

const script = fs.readFileSync(path.join(__dirname, '..', '..', 'main', 'resources', 'static', 'js', 'app.js'), 'utf8');

function node(properties = {}) {
    const classes = new Set();
    const listeners = {};
    return {
        style: {}, dataset: {}, attributes: {}, listeners, ...properties,
        classList: { add: (name) => classes.add(name), contains: (name) => classes.has(name),
            toggle: (name, on) => { if (on) classes.add(name); else classes.delete(name); } },
        addEventListener(name, callback) { listeners[name] = callback; },
        getAttribute(name) { return this.attributes[name]; },
        setAttribute(name, value) { this.attributes[name] = value; }
    };
}

function open(pathname, scrollY = 0) {
    const link = (href, also, offsetLeft) => node({ attributes: { href }, dataset: also ? { also } : {},
        offsetLeft, offsetTop: 5, offsetWidth: 80, offsetHeight: 44 });
    const links = [link('/menu;jsessionid=ABC', '/pizza', 100), link('/about', null, 200), link('/contact', null, 300),
        link('/cart', '/orders/checkout', 400), link('/profile', '/orders', 500)];
    const header = node({ querySelectorAll: () => links });
    const pill = node();
    const listeners = {};
    const window = {
        location: { pathname }, scrollY,
        addEventListener(name, callback) { listeners[name] = callback; },
        requestAnimationFrame(callback) { callback(); }
    };
    vm.runInNewContext(script, { window, document: {
        querySelectorAll: () => [],
        addEventListener() {}, getElementById: (id) => ({ 'site-header': header, 'nav-pill': pill })[id] || null
    } });
    const current = links.filter((item) => item.attributes['aria-current']).map((item) => item.attributes.href);
    return { header, pill, links, listeners, window, current };
}

test('header is transparent only at the top of the page', () => {
    const page = open('/menu');
    const transparent = () => page.header.classList.contains('is-top');
    assert.equal(transparent(), true);
    page.window.scrollY = 9;
    page.listeners.scroll();
    assert.equal(transparent(), false);
    page.window.scrollY = 0;
    page.listeners.scroll();
    assert.equal(transparent(), true);
});

test('a page opened already scrolled starts with the glass background', () => {
    const page = open('/menu', 500);
    assert.equal(page.header.classList.contains('is-top'), false);
});

test('header is never hidden and is glass by default in the style sheet', () => {
    const css = fs.readFileSync(path.join(__dirname, '..', '..', 'main', 'resources', 'static', 'css', 'style.css'), 'utf8');
    assert.doesNotMatch(css + script, /is-hidden|autohide/);
    assert.match(css, /\.site-header::before \{[^}]*backdrop-filter: blur/);
    assert.match(css, /\.site-header\.is-top::before \{ opacity: 0; \}/);
});

test('marks the current page including its subpages', () => {
    for (const [address, expected] of [['/menu', '/menu;jsessionid=ABC'], ['/pizza/margherita', '/menu;jsessionid=ABC'],
        ['/about', '/about'], ['/cart', '/cart'], ['/orders/checkout', '/cart'], ['/orders', '/profile'],
        ['/orders/7', '/profile'], ['/profile', '/profile'], ['/contact', '/contact']]) {
        assert.deepEqual(open(address).current, [expected], address);
    }
    for (const address of ['/', '/aboutus']) {
        const page = open(address);
        assert.deepEqual(page.current, []);
        assert.equal(page.pill.classList.contains('is-visible'), false);
    }
});

test('capsule slides to the pointed or focused link and back', () => {
    const page = open('/menu');
    assert.equal(page.pill.style.transform, 'translate(100px, 5px)');
    page.links[1].listeners.mouseenter();
    assert.equal(page.pill.style.transform, 'translate(200px, 5px)');
    page.links[1].listeners.mouseleave();
    assert.equal(page.pill.style.transform, 'translate(100px, 5px)');
    page.links[4].listeners.focus();
    assert.equal(page.pill.style.transform, 'translate(500px, 5px)');
    page.links[4].listeners.blur();
    assert.equal(page.pill.style.transform, 'translate(100px, 5px)');
});

function openPhone({ scrollY = 0 } = {}) {
    const focused = [];
    const documentListeners = {};
    const windowListeners = {};
    const media = node();
    const firstLink = node({ attributes: { href: '/menu' }, focus: () => focused.push('link'), closest: () => firstLink });
    const outside = node();
    const menu = node({ querySelector: () => firstLink, contains: (target) => target === firstLink || target === menu,
        closest: () => null });
    const button = node({ hidden: true, attributes: { 'aria-expanded': 'false', 'aria-label': 'Otvoriť menu' },
        focus: () => focused.push('button'), contains: (target) => target === button });
    const header = node({ querySelectorAll: () => [firstLink],
        contains: (target) => [menu, button, firstLink].includes(target) });
    let query;
    const window = { location: { pathname: '/' }, scrollY,
        addEventListener(name, callback) { windowListeners[name] = callback; },
        requestAnimationFrame(callback) { callback(); },
        matchMedia(value) { query = value; return media; } };
    vm.runInNewContext(script, { window, document: {
        querySelectorAll: () => [],
        addEventListener(name, callback) { documentListeners[name] = callback; },
        getElementById: (id) => ({ 'site-header': header, 'nav-pill': node(), 'menu-toggle': button, 'main-menu': menu })[id] || null
    } });
    return {
        header, menu, button, firstLink, outside, focused, media, documentListeners, windowListeners, window, query,
        press: (detail = 1) => button.listeners.click({ detail }),
        state: () => [header.classList.contains('is-open'), button.attributes['aria-expanded'], button.attributes['aria-label']]
    };
}

const OPEN = [true, 'true', 'Zavrieť menu'];
const CLOSED = [false, 'false', 'Otvoriť menu'];

test('hamburger is shown by the script and opens and closes the menu', () => {
    const page = openPhone();
    assert.equal(page.button.hidden, false);
    assert.equal(page.header.classList.contains('has-menu'), true);
    assert.deepEqual(page.state(), CLOSED);
    page.press();
    assert.deepEqual(page.state(), OPEN);
    page.press();
    assert.deepEqual(page.state(), CLOSED);
});

test('Escape closes the menu and returns the focus to the button', () => {
    const page = openPhone();
    page.documentListeners.keydown({ key: 'Escape' });
    assert.deepEqual(page.focused, []);
    page.press();
    page.documentListeners.keydown({ key: 'a' });
    assert.deepEqual(page.state(), OPEN);
    page.documentListeners.keydown({ key: 'Escape' });
    assert.deepEqual(page.state(), CLOSED);
    assert.deepEqual(page.focused, ['button']);
});

test('a tap outside or on a link closes the menu, a tap inside the panel does not', () => {
    const page = openPhone();
    page.press();
    page.documentListeners.pointerdown({ target: page.menu });
    page.menu.listeners.click({ target: page.menu });
    page.documentListeners.pointerdown({ target: page.button });
    assert.deepEqual(page.state(), OPEN);
    page.documentListeners.pointerdown({ target: page.outside });
    assert.deepEqual(page.state(), CLOSED);
    page.press();
    page.menu.listeners.click({ target: page.firstLink });
    assert.deepEqual(page.state(), CLOSED);
});

test('keyboard opening goes to the first link and leaving the header closes the menu', () => {
    const page = openPhone();
    page.press();
    assert.deepEqual(page.focused, []);
    page.press();
    page.press(0);
    assert.deepEqual(page.focused, ['link']);
    page.header.listeners.focusout({ relatedTarget: page.button });
    page.header.listeners.focusout({ relatedTarget: null });
    assert.deepEqual(page.state(), OPEN);
    page.header.listeners.focusout({ relatedTarget: page.outside });
    assert.deepEqual(page.state(), CLOSED);
});

test('open menu gives the header its background at the top of the page', () => {
    const page = openPhone();
    const transparent = () => page.header.classList.contains('is-top');
    assert.equal(transparent(), true);
    page.press();
    assert.equal(transparent(), false);
    page.windowListeners.scroll();
    assert.equal(transparent(), false);
    page.press();
    assert.equal(transparent(), true);
    const scrolled = openPhone({ scrollY: 300 });
    scrolled.press();
    scrolled.press();
    assert.equal(scrolled.header.classList.contains('is-top'), false);
});

test('menu closes when the window grows to the desktop size', () => {
    const page = openPhone();
    assert.equal(page.query, '(min-width: 768px)');
    page.press();
    page.media.listeners.change();
    assert.deepEqual(page.state(), CLOSED);
});
