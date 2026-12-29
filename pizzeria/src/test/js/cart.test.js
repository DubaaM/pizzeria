'use strict';

const assert = require('node:assert/strict');
const fs = require('node:fs');
const path = require('node:path');
const test = require('node:test');
const vm = require('node:vm');

const script = fs.readFileSync(path.join(__dirname, '..', '..', 'main', 'resources', 'static', 'js', 'cart.js'), 'utf8');

function element(textContent = '') {
    const listeners = {};
    return {
        textContent, listeners, attributes: {}, children: [],
        classList: { remove() {}, add() {} },
        addEventListener(name, callback) { listeners[name] = callback; },
        setAttribute(name, value) { this.attributes[name] = value; },
        getAttribute(name) { return this.attributes[name]; },
        append(...nodes) { this.children.push(...nodes); },
        remove() { this.removed = true; }
    };
}

function open(quantities) {
    const requests = [];
    const visited = [];
    const submitted = [];
    const documentListeners = {};
    const link = element();
    const badge = Object.assign(element('9'), { closest: () => link });
    const total = element('100,00');
    const toasts = element();
    const document = {
        activeElement: null,
        getElementById: (id) => ({ cart: section, 'cart-total': total })[id] || null,
        querySelector: (selector) => ({ '.cart-count': badge, '.toast-stack': toasts })[selector],
        createElement: () => element(),
        addEventListener(name, callback) { documentListeners[name] = callback; }
    };
    const rows = quantities.map((quantity, index) => {
        const row = { quantity: element(String(quantity)), lineTotal: element('10,00') };
        for (const name of ['minus', 'plus']) {
            row[name] = Object.assign(element(), { disabled: false, focus() { document.activeElement = this; } });
        }
        row.form = Object.assign(element(), { attributes: { action: `/cart/items/${index + 1}` },
            querySelector: (selector) => ({ '[data-quantity]': row.quantity, '[data-step="-1"]': row.minus,
                '[data-step="1"]': row.plus })[selector],
            closest: () => ({ querySelector: () => row.lineTotal }) });
        row.click = (name) => {
            if (!row[name].disabled) row.form.listeners.submit({ submitter: row[name], preventDefault() {} });
        };
        return row;
    });
    const section = { dataset: { cartUrl: '/cart' }, querySelectorAll: () => rows.map((row) => row.form) };
    class HTMLFormElement { submit() { submitted.push(this); } }
    vm.runInNewContext(script, {
        document, HTMLFormElement, URLSearchParams, AbortSignal: { timeout: () => undefined },
        FormData: class { *[Symbol.iterator]() { yield ['_csrf', 'token']; } },
        window: { location: { assign: (url) => visited.push(url) } },
        fetch: (url, options) => new Promise((resolve, reject) => requests.push({
            url, options, quantity: options.body.get('quantity'), reject,
            reply: (status, data) => resolve({ type: 'basic', status, ok: status === 200, json: async () => data }),
            redirect: () => resolve({ type: 'opaqueredirect', status: 0, ok: false })
        })) });
    const flush = () => new Promise((resolve) => setImmediate(resolve));
    return { rows, requests, visited, submitted, documentListeners, document, link, badge, total, toasts, flush };
}

const saved = (quantity, lineTotal, total, count) => ({ quantity, lineTotal, total, count });

test('sends the quantity with CSRF and shows only sums from the server', async () => {
    const page = open([2]);
    page.rows[0].click('plus');
    assert.equal(page.rows[0].quantity.textContent, '3');
    assert.equal(page.rows[0].lineTotal.textContent, '10,00');
    const request = page.requests[0];
    assert.equal(request.url, '/cart/items/1');
    assert.equal(request.options.method, 'POST');
    assert.equal(request.options.body.get('_csrf'), 'token');
    assert.equal(request.quantity, '3');
    request.reply(200, saved(3, '22,50', '32,50', 4));
    await page.flush();
    assert.equal(page.rows[0].lineTotal.textContent, '22,50');
    assert.equal(page.total.textContent, '32,50');
    assert.equal(page.badge.textContent, '4');
    assert.equal(page.link.attributes['aria-label'], 'Košík, počet kusov: 4');
    assert.equal(page.requests.length, 1);
});

test('fast clicks run one request at a time and end with the last quantity', async () => {
    const page = open([2, 5]);
    for (let i = 0; i < 5; i++) page.rows[0].click('plus');
    page.rows[0].click('minus');
    page.rows[1].click('minus');
    assert.equal(page.requests.length, 1);
    page.requests[0].reply(200, saved(3, '3', '3', 3));
    await page.flush();
    assert.equal(page.rows[0].quantity.textContent, '6');
    assert.deepEqual(page.requests.map((request) => [request.url, request.quantity]),
        [['/cart/items/1', '3'], ['/cart/items/1', '6']]);
    page.requests[1].reply(200, saved(6, '6', '6', 6));
    await page.flush();
    assert.deepEqual([page.requests[2].url, page.requests[2].quantity], ['/cart/items/2', '4']);
    page.requests[2].reply(200, saved(4, '4', '10', 10));
    await page.flush();
    assert.equal(page.requests.length, 3);
    assert.equal(page.total.textContent, '10');
});

test('stops at 1 and 20 and keeps the keyboard focus on a usable button', async () => {
    const page = open([2, 19]);
    page.document.activeElement = page.rows[0].minus;
    page.rows[0].click('minus');
    page.rows[0].click('minus');
    assert.equal(page.rows[0].quantity.textContent, '1');
    assert.equal(page.rows[0].minus.disabled, true);
    assert.equal(page.document.activeElement, page.rows[0].plus);
    page.rows[1].click('plus');
    page.rows[1].click('plus');
    assert.equal(page.rows[1].quantity.textContent, '20');
    assert.equal(page.rows[1].plus.disabled, true);
    assert.equal(page.rows[1].minus.disabled, false);
});

test('an error returns the last saved quantity and shows a Slovak message', async () => {
    for (const [fail, message] of [
        [(request) => request.reply(400, { message: 'Počet kusov musí byť od 1 do 20.' }), /od 1 do 20/],
        [(request) => request.reply(404, {}), /už nie je v košíku/],
        [(request) => request.reply(500, {}), /nepodarilo uložiť/],
        [(request) => request.reject(new Error('offline')), /nepodarilo uložiť/]]) {
        const page = open([2]);
        page.rows[0].click('plus');
        page.rows[0].click('plus');
        fail(page.requests[0]);
        await page.flush();
        assert.equal(page.rows[0].quantity.textContent, '2');
        assert.match(page.toasts.children[0].children[0].textContent, message);
        assert.equal(page.requests.length, 1);
        page.rows[0].click('plus');
        assert.equal(page.requests[1].quantity, '3');
    }
});

test('expired session opens the cart again, which leads to the login', async () => {
    for (const expire of [(request) => request.reply(403, {}), (request) => request.redirect()]) {
        const page = open([2]);
        page.rows[0].click('plus');
        expire(page.requests[0]);
        await page.flush();
        assert.deepEqual(page.visited, ['/cart']);
        assert.equal(page.toasts.children.length, 0);
    }
});

test('leaving the page waits for the last quantity and is cancelled by an error', async () => {
    const leave = (page) => {
        let prevented = false;
        const link = element();
        link.attributes.href = '/orders/checkout';
        page.documentListeners.click({ target: { closest: () => link }, button: 0, preventDefault() { prevented = true; } });
        return prevented;
    };
    const page = open([2]);
    assert.equal(leave(page), false);
    page.rows[0].click('plus');
    page.rows[0].click('plus');
    assert.equal(leave(page), true);
    page.requests[0].reply(200, saved(3, '3', '3', 3));
    await page.flush();
    assert.deepEqual(page.visited, []);
    page.requests[1].reply(200, saved(4, '4', '4', 4));
    await page.flush();
    assert.deepEqual(page.visited, ['/orders/checkout']);

    const failed = open([2]);
    failed.rows[0].click('plus');
    leave(failed);
    failed.requests[0].reply(500, {});
    await failed.flush();
    assert.deepEqual(failed.visited, []);

    const removing = open([2, 3]);
    removing.rows[0].click('plus');
    const form = {};
    removing.documentListeners.submit({ target: form, preventDefault() {} });
    assert.deepEqual(removing.submitted, []);
    removing.requests[0].reply(200, saved(3, '3', '3', 3));
    await removing.flush();
    assert.deepEqual(removing.submitted, [form]);
});
