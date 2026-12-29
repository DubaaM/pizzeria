'use strict';

const assert = require('node:assert/strict');
const fs = require('node:fs');
const path = require('node:path');
const test = require('node:test');
const vm = require('node:vm');

const script = fs.readFileSync(path.join(__dirname, '..', '..', 'main', 'resources', 'static', 'js', 'mini-cart.js'), 'utf8');
const ADDED = { name: '<b>Margherita</b>', size: 'Malá', image: '/images/margherita.webp', quantity: 3,
    lineTotal: '21,00', total: '1.029,50', count: 5 };

function open({ role = 'CUSTOMER', offer = true, badge = false, modal = true } = {}) {
    const document = {
        activeElement: null, listeners: {},
        addEventListener(name, callback) { this.listeners[name] = callback; },
        createElement: () => element()
    };
    function element(properties = {}) {
        const classes = new Set();
        return {
            listeners: {}, attributes: {}, children: [], dataset: {}, textContent: '', isConnected: true, ...properties,
            classList: { add: (name) => classes.add(name), remove: (name) => classes.delete(name),
                contains: (name) => classes.has(name) },
            addEventListener(name, callback) { this.listeners[name] = callback; },
            setAttribute(name, value) { this.attributes[name] = value; },
            removeAttribute(name) { delete this.attributes[name]; },
            getAttribute(name) { return this.attributes[name]; },
            append(...nodes) { nodes.forEach((node) => { node.parent = this; this.children.push(node); }); },
            remove() { if (this.parent) this.parent.children = this.parent.children.filter((node) => node !== this); },
            replaceWith(node) { this.replacement = node; },
            focus() { document.activeElement = this; }
        };
    }
    const requests = [];
    const visited = [];
    const timers = new Map();
    let nextTimer = 1;
    const forms = [1, 2].map(() => element({ attributes: { action: '/cart/items' }, dataset: { priceUrl: '/cart/price' } }));
    const windows = forms.map((form) => {
        const parts = Object.fromEntries(['minus', 'plus', 'count', 'quantity', 'price', 'error', 'close']
            .map((name) => [name, element()]));
        parts.price.textContent = '7,00';
        const submit = element();
        const sizes = ['7,00', '9,00', '12,00'].map((price, index) => element({ value: String(index + 1),
            checked: index === 0, dataset: { price } }));
        const dialog = element({ open: false, close() { this.open = false; },
            querySelector: (selector) => selector === '[data-add-to-cart]' ? form : parts[selector.match(/"(\w+)"/)[1]],
            querySelectorAll: (selector) => selector === '[name="variantId"]' ? sizes
                : [parts.close, sizes.find((size) => size.checked), parts.minus, parts.plus, submit].filter((node) => !node.disabled) });
        if (modal) dialog.showModal = function showModal() { this.open = true; };
        return { dialog, parts, sizes, submit };
    });
    const links = forms.map((form, index) => element({ className: 'button full',
        dataset: { addLink: role === 'CUSTOMER' ? 'sizes' : 'login', name: `Pizza ${index + 1}`, login: '/login' },
        attributes: { href: '/pizza/x' }, closest: () => ({ querySelector: () => windows[index].dialog }) }));
    const fields = Object.fromEntries(['image', 'name', 'size', 'quantity', 'lineTotal', 'total', 'cart', 'continue', 'close']
        .map((name) => [name, element()]));
    fields.image.querySelector = () => fields.image.children[0] || null;
    const panel = element({ hidden: true, dataset: { base: '/', login: '/login' },
        querySelector: (selector) => fields[selector.match(/"(\w+)"/)[1]],
        contains: (node) => node === panel || Object.values(fields).includes(node) });
    const cartLink = element();
    cartLink.querySelector = () => cartLink.children[0] || null;
    if (badge) cartLink.append(element({ textContent: '2' }));
    const status = element();
    const toasts = element();
    document.getElementById = (id) => role === 'CUSTOMER'
        ? { 'mini-cart': panel, 'mini-cart-status': status, 'cart-link': cartLink }[id] : null;
    document.querySelector = (selector) => ({ '.toast-stack': toasts, '.pizza-grid': offer ? {} : null })[selector];
    document.querySelectorAll = (selector) => selector === '[data-add-link]' ? (offer ? links : [])
        : selector === '[data-add-to-cart]' && role === 'CUSTOMER' ? forms : [];
    vm.runInNewContext(script, {
        document, URLSearchParams, AbortSignal: { timeout: () => undefined },
        setTimeout: (callback, delay) => { timers.set(nextTimer, { callback, delay }); return nextTimer++; },
        clearTimeout: (id) => timers.delete(id),
        FormData: class { *[Symbol.iterator]() { yield ['_csrf', 'token']; yield ['quantity', '1']; yield ['variantId', '7']; } },
        window: { location: { assign: (url) => visited.push(url) } },
        fetch: (url, options) => new Promise((resolve, reject) => requests.push({ url, options, reject,
            reply: (code, data) => resolve({ type: 'basic', status: code, ok: code === 200, json: async () => data }),
            redirect: () => resolve({ type: 'opaqueredirect', status: 0, ok: false }) }))
    });
    const page = { document, requests, visited, timers, forms, windows, links, fields, panel, cartLink, status, toasts, element,
        flush: () => new Promise((resolve) => setImmediate(resolve)),
        isOpen: () => panel.classList.contains('is-open'),
        submit(index = 0, detail = 1) {
            const submitter = element();
            forms[index].listeners.click({ detail });
            forms[index].listeners.submit({ submitter, preventDefault() {} });
            return submitter;
        },
        async add(detail = 1) {
            const submitter = page.submit(0, detail);
            requests.at(-1).reply(200, ADDED);
            await page.flush();
            return submitter;
        },
        elapse() {
            const [id, timer] = [...timers][0];
            timers.delete(id);
            timer.callback();
        } };
    return page;
}

test('the button opens a window that starts with one piece of the first size', () => {
    const page = open();
    const button = page.links[0].replacement;
    assert.equal(button.textContent, 'Pridať do košíka');
    assert.equal(button.attributes['aria-label'], 'Pridať do košíka: Pizza 1');
    assert.equal(button.attributes['aria-haspopup'], 'dialog');
    button.listeners.click();
    const { dialog, sizes, parts } = page.windows[0];
    assert.equal(dialog.open, true);
    assert.equal(page.windows[1].dialog.open, false);
    assert.equal(page.document.activeElement, sizes[0]);
    parts.plus.listeners.click();
    sizes[0].checked = false;
    sizes[2].checked = true;
    parts.close.listeners.click();
    button.listeners.click();
    assert.equal(sizes[0].checked, true);
    assert.equal(parts.count.textContent, '1');
    assert.equal(parts.quantity.value, '1');
});

test('without dialog support the link stays', () => {
    const page = open({ modal: false });
    assert.equal(page.links[0].replacement, undefined);
    assert.equal(page.links[0].attributes.href, '/pizza/x');
});

test('the window closes with X, Escape and the background and returns the focus', () => {
    for (const close of [
        ({ parts }) => parts.close.listeners.click(),
        ({ dialog }) => dialog.listeners.cancel({ preventDefault() {} }),
        ({ dialog }) => { dialog.listeners.pointerdown({ target: dialog }); dialog.listeners.click({ target: dialog }); }]) {
        const page = open();
        page.links[0].replacement.listeners.click();
        const current = page.windows[0];
        // A press that starts inside, such as selecting a text, does not close it.
        current.dialog.listeners.pointerdown({ target: current.parts.price });
        current.dialog.listeners.click({ target: current.dialog });
        assert.equal(current.dialog.open, true);
        close(current);
        assert.equal(current.dialog.open, false);
        assert.equal(page.document.activeElement, page.links[0].replacement);
    }
});

test('Tab goes round inside the window', () => {
    const page = open();
    page.links[0].replacement.listeners.click();
    const { dialog, parts, submit } = page.windows[0];
    let prevented = 0;
    const tab = (shiftKey) => dialog.listeners.keydown({ key: 'Tab', shiftKey, preventDefault() { prevented++; } });
    tab(false);
    assert.equal(prevented, 0);
    submit.focus();
    tab(false);
    assert.equal(page.document.activeElement, parts.close);
    tab(true);
    assert.equal(page.document.activeElement, submit);
    assert.equal(prevented, 2);
});

test('the quantity stays from 1 to 20 and the price comes from the server', async () => {
    const page = open();
    page.links[0].replacement.listeners.click();
    const { sizes, parts } = page.windows[0];
    assert.equal(parts.minus.disabled, true);
    parts.minus.listeners.click();
    assert.equal(parts.count.textContent, '1');
    assert.equal(parts.price.textContent, '7,00');
    parts.plus.focus();
    for (let i = 0; i < 25; i++) parts.plus.listeners.click();
    assert.equal(parts.count.textContent, '20');
    assert.equal(parts.quantity.value, '20');
    assert.equal(parts.plus.disabled, true);
    assert.equal(page.document.activeElement, parts.minus);
    // One request at a time; the answer to an older quantity is not shown.
    assert.deepEqual(page.requests.map((request) => request.url), ['/cart/price?variantId=1&quantity=2']);
    page.requests[0].reply(200, { price: '14,00' });
    await page.flush();
    assert.equal(parts.price.textContent, '7,00');
    assert.equal(page.requests[1].url, '/cart/price?variantId=1&quantity=20');
    page.requests[1].reply(200, { price: '140,00' });
    await page.flush();
    assert.equal(parts.price.textContent, '140,00');
    sizes[0].checked = false;
    sizes[1].checked = true;
    sizes[1].listeners.change();
    page.requests[2].reply(500, {});
    await page.flush();
    assert.equal(parts.price.textContent, '–');
    assert.equal(page.requests.length, 3);
});

test('an error stays readable in the open window', async () => {
    const page = open();
    page.links[0].replacement.listeners.click();
    page.submit();
    page.requests[0].reply(400, { message: 'V košíku môže byť najviac 20 kusov.' });
    await page.flush();
    const { dialog, parts } = page.windows[0];
    assert.equal(parts.error.textContent, 'V košíku môže byť najviac 20 kusov.');
    assert.equal(dialog.open, true);
    assert.equal(page.toasts.children.length, 0);
    parts.close.listeners.click();
    page.links[0].replacement.listeners.click();
    assert.equal(parts.error.textContent, '');
});

test('the page behind the window does not scroll and nothing moves with reduced motion', () => {
    const css = fs.readFileSync(path.join(__dirname, '..', '..', 'main', 'resources', 'static', 'css', 'style.css'), 'utf8');
    assert.match(css, /html:has\(\.size-dialog\[open\]\) \{ overflow: hidden;/);
    assert.match(css.slice(css.indexOf('(prefers-reduced-motion: reduce)')), /\.size-dialog::backdrop \{ transition: none; \}/);
});

test('a guest is led to the login', () => {
    const page = open({ role: 'GUEST' });
    assert.equal(page.links[0].attributes.href, '/login');
    assert.equal(page.links[0].textContent, 'Pridať do košíka');
    assert.equal(page.links[0].replacement, undefined);
});

test('adds with CSRF and shows only the data from the server, as text', async () => {
    const page = open();
    page.links[0].replacement.listeners.click();
    page.windows[0].submit.focus();
    await page.add();
    const { url, options } = page.requests[0];
    assert.equal(url, '/cart/items');
    assert.equal(options.method, 'POST');
    assert.deepEqual(Object.fromEntries(options.body), { _csrf: 'token', quantity: '1', variantId: '7' });
    for (const [name, value] of Object.entries({ name: '<b>Margherita</b>', size: 'Malá', quantity: '3',
        lineTotal: '21,00', total: '1.029,50' })) assert.equal(page.fields[name].textContent, value);
    assert.equal(page.fields.image.children[0].src, '/images/margherita.webp');
    assert.match(page.status.textContent, /Pridané do košíka/);
    assert.equal(page.panel.hidden, false);
    assert.equal(page.isOpen(), true);
    assert.equal(page.windows[0].dialog.open, false);
    assert.equal(page.document.activeElement, page.links[0].replacement);
    await page.add();
    assert.equal(page.fields.image.children.length, 1);
    page.fields.image.children[0].listeners.error();
    assert.equal(page.fields.image.children.length, 0);
});

test('the number on the bag is updated, or created for an empty cart', async () => {
    for (const badge of [true, false]) {
        const page = open({ badge });
        await page.add();
        assert.equal(page.cartLink.children.length, 1);
        assert.equal(page.cartLink.children[0].textContent, '5');
        assert.equal(page.cartLink.attributes['aria-label'], 'Košík, počet kusov: 5');
    }
});

test('closes with X, Escape, a click outside, and after five seconds', async () => {
    for (const close of [
        (page) => page.fields.close.listeners.click(),
        (page) => page.document.listeners.keydown({ key: 'Escape' }),
        (page) => page.document.listeners.pointerdown({ target: page.element() }),
        (page) => page.elapse()]) {
        const page = open();
        await page.add();
        assert.deepEqual([...page.timers.values()].map((timer) => timer.delay), [5000]);
        page.document.listeners.pointerdown({ target: page.fields.name });
        assert.equal(page.isOpen(), true);
        close(page);
        assert.equal(page.isOpen(), false);
        assert.equal(page.timers.size, 0);
    }
});

test('does not close by itself under the mouse or with the focus inside', async () => {
    const page = open();
    await page.add();
    page.panel.listeners.pointerenter({ pointerType: 'mouse' });
    assert.equal(page.timers.size, 0);
    page.panel.listeners.focusin();
    page.panel.listeners.pointerleave();
    assert.equal(page.timers.size, 0);
    page.panel.listeners.focusout({ relatedTarget: page.fields.close });
    assert.equal(page.timers.size, 0);
    page.panel.listeners.focusout({ relatedTarget: null });
    assert.equal(page.timers.size, 1);
    page.panel.listeners.pointerenter({ pointerType: 'touch' });
    assert.equal(page.timers.size, 1);
});

test('adding from the keyboard moves the focus to the panel and back', async () => {
    const page = open();
    const opener = page.links[0].replacement;
    opener.listeners.click();
    await page.add(0);
    assert.equal(page.document.activeElement, page.fields.cart);
    page.document.listeners.keydown({ key: 'Escape' });
    assert.equal(page.document.activeElement, opener);
    const detail = open({ offer: false });
    const submitter = await detail.add(0);
    detail.fields.close.listeners.click();
    assert.equal(detail.document.activeElement, submitter);
});

test('continue closes the panel in the offer and follows the link elsewhere', async () => {
    for (const offer of [true, false]) {
        const page = open({ offer });
        await page.add();
        let prevented = false;
        page.fields.continue.listeners.click({ preventDefault() { prevented = true; } });
        assert.equal(prevented, offer);
        assert.equal(page.isOpen(), !offer);
    }
});

test('a double click adds once and a later click adds again', async () => {
    const page = open();
    page.submit();
    page.submit();
    assert.equal(page.requests.length, 1);
    page.requests[0].reply(200, ADDED);
    await page.flush();
    page.submit();
    assert.equal(page.requests.length, 2);
});

test('errors show a Slovak message, no panel and no second request', async () => {
    for (const [fail, message] of [
        [(request) => request.reply(400, { message: 'V košíku môže byť najviac 20 kusov.' }), /najviac 20 kusov/],
        [(request) => request.reply(400, {}), /Skontrolujte veľkosť/],
        [(request) => request.reply(404, {}), /už nie je dostupná/],
        [(request) => request.reply(500, {}), /Skontrolujte košík/],
        [(request) => request.reject(new Error('offline')), /Skontrolujte košík/]]) {
        const page = open();
        page.submit();
        fail(page.requests[0]);
        await page.flush();
        assert.match(page.toasts.children[0].children[0].textContent, message);
        assert.equal(page.isOpen(), false);
        assert.equal(page.requests.length, 1);
        assert.deepEqual(page.visited, []);
    }
});

test('cards added by a search open their window and add to the cart', async () => {
    const page = open();
    const [link] = page.links;
    const [form] = page.forms;
    page.links.forEach((old) => { delete old.replacement; });
    page.forms.forEach((old) => { old.listeners = {}; old.isConnected = false; });
    page.document.listeners['cards:added']({ detail: { querySelectorAll: (selector) =>
        selector === '[data-add-link]' ? [link] : [form] } });
    form.isConnected = true;
    link.replacement.listeners.click();
    assert.equal(page.windows[0].dialog.open, true);
    await page.add();
    assert.equal(page.requests.length, 1);
    assert.equal(page.isOpen(), true);
    // The card disappears while the panel is open: the focus goes to the bag instead.
    link.replacement.isConnected = false;
    page.fields.cart.focus();
    page.document.listeners.keydown({ key: 'Escape' });
    assert.equal(page.document.activeElement, page.cartLink);
});

test('an expired session leads to the login', async () => {
    for (const expire of [(request) => request.reply(403, {}), (request) => request.redirect()]) {
        const page = open();
        page.submit();
        expire(page.requests[0]);
        await page.flush();
        assert.deepEqual(page.visited, ['/login']);
        assert.equal(page.toasts.children.length, 0);
    }
});
