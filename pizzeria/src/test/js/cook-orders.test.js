'use strict';

const assert = require('node:assert/strict');
const fs = require('node:fs');
const path = require('node:path');
const test = require('node:test');
const vm = require('node:vm');

const script = fs.readFileSync(path.join(__dirname, '..', '..', 'main', 'resources', 'static', 'js', 'cook-orders.js'), 'utf8');

function element() {
    return {
        textContent: '', hidden: false, children: [],
        append(...nodes) { this.children.push(...nodes); },
        replaceChildren(...nodes) { this.children = nodes; this.renders = (this.renders || 0) + 1; },
        // The page must never build HTML from order data.
        set innerHTML(value) { throw new Error('innerHTML used'); },
        insertAdjacentHTML() { throw new Error('insertAdjacentHTML used'); }
    };
}

function card(action) {
    const form = element();
    let url = `/cook/orders/0/${action}`;
    form.getAttribute = () => url;
    form.setAttribute = (name, value) => { url = value; };
    const parts = { '[data-id]': element(), '[data-created]': element(), '[data-items]': element(),
        '[data-note]': element(), form };
    return { querySelector: (selector) => parts[selector] };
}

function start(responses) {
    const byId = {};
    for (const name of ['mine', 'available']) {
        byId[`${name}-list`] = element();
        byId[`${name}-empty`] = element();
        byId[`${name}-template`] = { content: { firstElementChild: {
            cloneNode: () => card(name === 'mine' ? 'ready' : 'take') } } };
    }
    byId['cook-orders'] = { dataset: { pageUrl: '/cook/orders', dataUrl: '/cook/orders/data' } };
    byId['cook-orders-status'] = Object.assign(element(), { textContent: 'ok' });
    const timers = [];
    const requests = [];
    const visited = [];
    vm.runInNewContext(script, {
        document: { getElementById: (id) => byId[id] || null, createElement: element },
        window: { location: { assign: (url) => visited.push(url) } },
        fetch: async (url, options) => {
            requests.push({ url, options });
            const response = responses.shift();
            if (response instanceof Error) throw response;
            return response;
        },
        setTimeout: (callback, delay) => timers.push({ callback, delay }),
        AbortSignal
    });
    return { byId, timers, requests, visited, tick: () => timers.shift().callback() };
}

const ok = (board) => ({ type: 'basic', status: 200, ok: true, text: async () => JSON.stringify(board) });
const order = { id: 7, createdAt: '15.01.2026 12:00', note: '<img src=x onerror=alert(1)>',
    items: [{ name: '<b>Pizza</b>', size: 'Malá', quantity: 2 }] };

test('refreshes every 10 seconds and renders customer text only as text', async () => {
    const page = start([ok({ available: [order], mine: [] })]);
    assert.equal(page.timers[0].delay, 10000);
    await page.tick();
    assert.equal(page.requests[0].url, '/cook/orders/data');
    assert.equal(page.requests[0].options.headers['X-Requested-With'], 'XMLHttpRequest');
    const rendered = page.byId['available-list'].children[0];
    assert.equal(rendered.querySelector('[data-note]').textContent, order.note);
    assert.equal(rendered.querySelector('[data-items]').children[0].children[0].textContent, '<b>Pizza</b> · Malá');
    assert.equal(rendered.querySelector('form').getAttribute('action'), '/cook/orders/7/take');
    assert.equal(page.byId['available-empty'].hidden, true);
    assert.equal(page.byId['mine-empty'].hidden, false);
    assert.equal(page.timers[0].delay, 10000);
});

test('leaves an unchanged list alone', async () => {
    const page = start([ok({ available: [order], mine: [] }), ok({ available: [order], mine: [] })]);
    await page.tick();
    await page.tick();
    assert.equal(page.byId['available-list'].renders, 1);
});

test('expired session or lost role opens the page again and stops the refresh', async () => {
    for (const response of [{ type: 'opaqueredirect', status: 0 }, { type: 'basic', status: 401 }, { type: 'basic', status: 403 }]) {
        const page = start([response]);
        await page.tick();
        assert.deepEqual(page.visited, ['/cook/orders']);
        assert.equal(page.timers.length, 0);
    }
});

test('a failed refresh shows a message and is tried again', async () => {
    const page = start([new Error('offline'), { type: 'basic', status: 500, ok: false }, ok({ available: [], mine: [] })]);
    await page.tick();
    assert.match(page.byId['cook-orders-status'].textContent, /nepodarilo/);
    await page.tick();
    assert.match(page.byId['cook-orders-status'].textContent, /nepodarilo/);
    await page.tick();
    assert.equal(page.byId['cook-orders-status'].textContent, 'ok');
    assert.deepEqual(page.visited, []);
});
