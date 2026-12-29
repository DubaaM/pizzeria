'use strict';

const assert = require('node:assert/strict');
const fs = require('node:fs');
const path = require('node:path');
const test = require('node:test');
const vm = require('node:vm');

const read = (...parts) => fs.readFileSync(path.join(__dirname, '..', '..', 'main', 'resources', 'static', ...parts), 'utf8');
const script = read('js', 'menu.js');

function element(properties = {}) {
    const classes = new Set();
    return {
        listeners: {}, attributes: {}, dataset: {}, textContent: '', ...properties,
        classList: { add: (name) => classes.add(name), contains: (name) => classes.has(name),
            toggle: (name, on) => (on ? classes.add(name) : classes.delete(name)) },
        addEventListener(name, callback) { this.listeners[name] = callback; },
        setAttribute(name, value) { this.attributes[name] = value; },
        removeAttribute(name) { delete this.attributes[name]; },
        getAttribute(name) { return this.attributes[name] ?? null; }
    };
}

function open({ search = '', tag = '' } = {}) {
    const requests = [];
    const timers = new Map();
    const history = [];
    const prepared = [];
    const windowListeners = {};
    let nextTimer = 1;
    let dialog = null;
    const form = element({ attributes: { action: '/menu' } });
    const input = element({ value: search });
    const chips = ['', '1', '2'].map((id) => element({ dataset: { tag: id },
        attributes: id === tag ? { 'aria-current': 'true' } : {} }));
    const cards = [];
    const results = element({
        cards: ['old'],
        contains: (node) => cards.includes(node),
        querySelector: () => dialog,
        replaceChildren(...nodes) { this.cards = nodes; },
        focus() { document.activeElement = results; }
    });
    const count = element();
    const error = element();
    const byId = { 'menu-search': form, search: input, 'menu-results': results, 'menu-count': count, 'menu-error': error };
    const document = {
        activeElement: input,
        getElementById: (id) => byId[id],
        querySelectorAll: () => chips,
        dispatchEvent: (event) => prepared.push([event.type, event.detail])
    };
    const window = { location: { search: '' }, addEventListener(name, callback) { windowListeners[name] = callback; } };
    vm.runInNewContext(script, {
        document, window, URLSearchParams, AbortController,
        CustomEvent: class { constructor(type, { detail }) { this.type = type; this.detail = detail; } },
        DOMParser: class { parseFromString(text) {
            return { getElementById: () => (text ? { childNodes: [text], dataset: { count: '1' } } : null) };
        } },
        history: { replaceState: (a, b, url) => history.push(['replace', url]), pushState: (a, b, url) => history.push(['push', url]) },
        setTimeout: (callback, delay) => { timers.set(nextTimer, { callback, delay }); return nextTimer++; },
        clearTimeout: (id) => timers.delete(id),
        fetch: (url, options) => new Promise((resolve, reject) => requests.push({ url, options, reject,
            reply: (text, status = 200) => resolve({ ok: status === 200, status, text: async () => text }) }))
    });
    const click = (extra = {}) => ({ button: 0, prevented: false, preventDefault() { this.prevented = true; }, ...extra });
    return {
        requests, timers, history, prepared, form, input, chips, results, count, error, document, click, cards,
        openDialog() { dialog = element(); return dialog; },
        flush: () => new Promise((resolve) => setImmediate(resolve)),
        type(value) { input.value = value; input.listeners.input(); },
        elapse(delay) {
            for (const [id, timer] of [...timers]) {
                if (timer.delay === delay) { timers.delete(id); timer.callback(); }
            }
        },
        back(query) { window.location.search = query; windowListeners.popstate(); }
    };
}

test('searches 300 ms after the last key and leaves the field alone', async () => {
    const page = open();
    for (const text of ['s', 'su', 'sunkova ']) page.type(text);
    assert.deepEqual([...page.timers.values()].map((timer) => timer.delay), [300]);
    assert.equal(page.requests.length, 0);
    page.elapse(300);
    assert.deepEqual(page.requests.map((request) => request.url), ['/menu?search=sunkova']);
    assert.equal(page.requests[0].options.headers['X-Requested-With'], 'XMLHttpRequest');
    assert.deepEqual(page.history, [['replace', '/menu?search=sunkova']]);
    assert.equal(page.results.attributes['aria-busy'], 'true');
    page.requests[0].reply('Šunková');
    await page.flush();
    assert.deepEqual(page.results.cards, ['Šunková']);
    assert.equal(page.count.textContent, 'Počet nájdených pízz: 1');
    assert.equal(page.input.value, 'sunkova ');
    assert.equal(page.document.activeElement, page.input);
    assert.equal(page.results.attributes['aria-busy'], undefined);
    assert.deepEqual(page.prepared, [['cards:added', page.results]]);
    assert.equal(page.timers.size, 0);
});

test('an older answer never replaces a newer one', async () => {
    const page = open();
    page.type('a');
    page.elapse(300);
    page.type('ab');
    page.elapse(300);
    assert.equal(page.requests[0].options.signal.aborted, true);
    page.requests[1].reply('new');
    await page.flush();
    page.requests[0].reply('old');
    await page.flush();
    assert.deepEqual(page.results.cards, ['new']);
    // Returning to the shown text needs no request, and the running one is not used.
    page.type('abc');
    page.elapse(300);
    page.type('ab');
    page.elapse(300);
    page.requests[2].reply('late');
    await page.flush();
    assert.equal(page.requests.length, 3);
    assert.deepEqual(page.results.cards, ['new']);
    assert.equal(page.results.attributes['aria-busy'], undefined);
});

test('Enter searches at once, and only once', () => {
    const page = open();
    page.type('syr');
    page.form.listeners.submit(page.click());
    page.elapse(300);
    assert.deepEqual(page.requests.map((request) => request.url), ['/menu?search=syr']);
});

test('a category keeps the search, marks itself and is a new step in the history', async () => {
    const page = open({ search: 'sýr & č' });
    const event = page.click();
    page.chips[2].listeners.click(event);
    const url = '/menu?search=s%C3%BDr+%26+%C4%8D&tag=2';
    assert.equal(event.prevented, true);
    assert.equal(page.requests[0].url, url);
    assert.deepEqual(page.history, [['push', url]]);
    assert.deepEqual(page.chips.map((chip) => chip.attributes['aria-current']), [undefined, undefined, 'true']);
    assert.equal(page.chips[2].classList.contains('selected'), true);
    page.requests[0].reply('x');
    await page.flush();
    page.type('');
    page.elapse(300);
    assert.equal(page.requests[1].url, '/menu?tag=2');
    assert.equal(page.chips[1].attributes.href, '/menu?tag=1');
    page.chips[0].listeners.click(page.click());
    assert.equal(page.requests[2] && page.requests[2].url, '/menu');
    const newTab = page.click({ ctrlKey: true });
    page.chips[1].listeners.click(newTab);
    assert.equal(newTab.prevented, false);
});

test('Back restores the search and the category', () => {
    const page = open({ search: 'a', tag: '1' });
    page.back('?search=syr&tag=2');
    assert.equal(page.input.value, 'syr');
    assert.equal(page.requests[0].url, '/menu?search=syr&tag=2');
    assert.equal(page.chips[2].attributes['aria-current'], 'true');
    page.back('?tag=999');
    assert.equal(page.requests[1].url, '/menu');
    assert.deepEqual(page.history, []);
});

test('the reset button clears the search and the category', async () => {
    const page = open({ search: 'xyz', tag: '1' });
    const reset = element({ closest: () => reset });
    page.cards.push(reset);
    page.document.activeElement = reset;
    page.results.listeners.click(page.click({ target: { closest: () => null } }));
    assert.equal(page.requests.length, 0);
    page.results.listeners.click(page.click({ target: reset }));
    assert.equal(page.input.value, '');
    assert.equal(page.requests[0].url, '/menu');
    assert.deepEqual(page.history, [['push', '/menu']]);
    page.requests[0].reply('all');
    await page.flush();
    assert.equal(page.document.activeElement, page.results);
});

test('an error keeps the old cards, shows a Slovak message and allows another try', async () => {
    for (const fail of [(page) => page.requests[0].reply('', 500), (page) => page.requests[0].reply(''),
        (page) => page.requests[0].reject(new Error('offline'))]) {
        const page = open();
        page.type('a');
        page.elapse(300);
        fail(page);
        await page.flush();
        assert.deepEqual(page.results.cards, ['old']);
        assert.match(page.error.textContent, /nepodarilo načítať/);
        page.form.listeners.submit(page.click());
        assert.equal(page.requests.length, 2);
        assert.equal(page.error.textContent, '');
    }
});

test('cards wait until an open size window is closed', async () => {
    const page = open();
    const dialog = page.openDialog();
    page.type('a');
    page.elapse(300);
    page.requests[0].reply('new');
    await page.flush();
    assert.deepEqual(page.results.cards, ['old']);
    dialog.listeners.close();
    await page.flush();
    assert.deepEqual(page.results.cards, ['new']);
});

test('new cards are animated only when motion is allowed', () => {
    const css = read('css', 'style.css').replace(/\r/g, '');
    const start = css.indexOf('.menu-results.is-new .pizza-card {');
    assert.ok(start > 0);
    assert.equal(css.slice(0, start).trimEnd().split('\n').at(-1), '@media (prefers-reduced-motion: no-preference) {');
});
