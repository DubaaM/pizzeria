'use strict';

const assert = require('node:assert/strict');
const fs = require('node:fs');
const path = require('node:path');
const test = require('node:test');
const vm = require('node:vm');

const script = fs.readFileSync(path.join(__dirname, '..', '..', 'main', 'resources', 'static', 'js', 'pizza-carousel.js'), 'utf8');

const PITCH = 300; // one pizza with the space after it

function classes(...names) {
    const set = new Set(names);
    return { add: (name) => set.add(name), remove: (name) => set.delete(name), contains: (name) => set.has(name) };
}

function node(attributes = {}, classList = classes()) {
    return { attributes, classList, setAttribute(name, value) { attributes[name] = value; } };
}

function setup({ pizzas = 2, width = 1000, reduce = false } = {}) {
    const listeners = {};
    const added = [];
    const properties = {};
    const animation = { currentTime: 0, state: 'running',
        pause() { this.state = 'paused'; }, play() { this.state = 'running'; } };
    const items = [];
    let before = null;
    const slide = (name) => {
        const item = node();
        Object.assign(item, {
            name, link: node(), image: node({ loading: 'lazy' }, classes('loaded')),
            querySelectorAll: (selector) => ({ a: [item.link], img: [item.image] })[selector],
            cloneNode() {
                const copy = slide(name);
                copy.image.attributes.loading = item.image.attributes.loading;
                return copy;
            },
            remove() {
                if (item === before) before = null;
                else items.splice(items.indexOf(item), 1);
            }
        });
        Object.defineProperty(item, 'offsetLeft', { get: () => items.indexOf(item) * PITCH });
        return item;
    };
    for (let i = 0; i < pizzas; i++) items.push(slide(`pizza${i}`));
    const originals = [...items];
    const track = {
        get children() { return items; },
        append(item) { items.push(item); },
        prepend(item) { before = item; },
        style: { setProperty(name, value) { properties[name] = value; } },
        getAnimations: () => [animation]
    };
    const row = { clientWidth: width, scrollLeft: 0, classList: classes(), querySelector: () => track,
        addEventListener(name, callback) { listeners[name] = callback; } };
    const motion = { matches: reduce, addEventListener(name, callback) { this[name] = callback; } };
    let resized;
    const document = {
        getElementById: (id) => (id === 'pizza-row' ? row : null),
        dispatchEvent(event) { added.push([event.type, event.detail]); }
    };
    vm.runInNewContext(script, {
        document,
        window: { matchMedia: () => motion },
        CustomEvent: class { constructor(type, options) { this.type = type; this.detail = options.detail; } },
        ResizeObserver: class { constructor(callback) { resized = callback; } observe() {} }
    });
    return { items, originals, row, motion, properties, added, animation, listeners,
        before: () => before, copies: () => [...items.slice(pizzas), ...(before ? [before] : [])], resize(value) { row.clientWidth = value; resized(); } };
}

test('repeats few pizzas until they fill the width and adds an identical second half', () => {
    const page = setup({ pizzas: 2, width: 1000 });
    // 600 px are too few for 1000 px, so the set is repeated twice and then copied.
    assert.equal(page.items.length, 8);
    const names = page.items.map((item) => item.name);
    assert.deepEqual(names.slice(0, 4), names.slice(4));
    assert.equal(page.before().name, 'pizza1');
    assert.equal(page.properties['--row-distance'], '1200px');
    assert.equal(page.properties['--row-duration'], '30s');
    assert.equal(page.row.classList.contains('is-moving'), true);
});

test('keeps the same speed for many pizzas and copies them only once', () => {
    const page = setup({ pizzas: 10, width: 1000 });
    assert.equal(page.items.length, 20);
    assert.equal(page.properties['--row-distance'], '3000px');
    assert.equal(page.properties['--row-duration'], '75s');
});

test('hides the copies from screen readers and the keyboard and lets app.js show their pictures', () => {
    const page = setup();
    page.originals.forEach((item) => {
        assert.equal(item.attributes['aria-hidden'], undefined);
        assert.equal(item.link.attributes.tabindex, undefined);
        assert.equal(item.image.classList.contains('loaded'), true);
    });
    page.copies().forEach((item) => {
        assert.equal(item.attributes['aria-hidden'], 'true');
        assert.equal(item.link.attributes.tabindex, '-1');
        assert.equal(item.image.classList.contains('loaded'), false);
    });
    assert.ok(page.items.every((item) => item.image.attributes.loading === 'eager'));
    assert.deepEqual(page.added.map(([type]) => type), page.copies().map(() => 'cards:added'));
    assert.deepEqual(new Set(page.added.map(([, item]) => item)), new Set(page.copies()));
});

test('resizing does not add extra copies', () => {
    const page = setup({ pizzas: 2, width: 1000 });
    const before = page.before();
    for (let i = 0; i < 5; i++) page.resize(1000);
    assert.equal(page.items.length, 8);
    assert.equal(page.before(), before);
    page.resize(1700);
    assert.equal(page.items.length, 12);
    assert.equal(page.properties['--row-distance'], '1800px');
    page.resize(500);
    assert.equal(page.items.length, 4);
    assert.equal(page.properties['--row-distance'], '600px');
    page.resize(1000);
    assert.equal(page.items.length, 8);
    assert.deepEqual(page.items.slice(0, 2), page.originals);
});

test('reduced motion creates no copies, also when it is switched on later', () => {
    const page = setup({ reduce: true });
    assert.equal(page.items.length, 2);
    assert.equal(page.added.length, 0);
    assert.equal(page.row.classList.contains('is-moving'), false);
    assert.ok(page.items.every((item) => item.image.attributes.loading === 'eager'));

    page.motion.matches = false;
    page.motion.change();
    assert.equal(page.items.length, 8);
    page.motion.matches = true;
    page.motion.change();
    assert.deepEqual(page.items, page.originals);
    assert.equal(page.before(), null);
    assert.equal(page.row.classList.contains('is-moving'), false);
});

test('moves the row to a pizza focused by the keyboard but not by the mouse', () => {
    const page = setup({ pizzas: 4 });
    const focus = (visible) => page.listeners.focusin({ target: { closest: () => page.originals[2], matches: () => visible } });
    focus(false);
    assert.equal(page.animation.currentTime, 0);
    assert.equal(page.animation.state, 'running');
    page.listeners.focusout();
    assert.equal(page.animation.state, 'running');
    page.row.scrollLeft = 80;
    focus(true);
    assert.equal(page.animation.currentTime, 15000);
    assert.equal(page.animation.state, 'paused');
    page.listeners.focusout();
    assert.equal(page.animation.state, 'running');
    assert.equal(page.animation.currentTime, 15000);
    assert.equal(page.row.scrollLeft, 0);
    page.row.scrollLeft = 80;
    page.listeners.scroll();
    assert.equal(page.row.scrollLeft, 0);
});

test('the mouse does not stop the row', () => {
    const page = setup();
    assert.deepEqual(Object.keys(page.listeners).filter((name) => /mouse|pointer|click/.test(name)), []);
    const css = fs.readFileSync(path.join(__dirname, '..', '..', 'main', 'resources', 'static', 'css', 'style.css'), 'utf8');
    assert.doesNotMatch(css, /animation-play-state/);
});
