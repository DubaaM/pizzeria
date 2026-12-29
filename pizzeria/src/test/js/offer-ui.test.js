'use strict';

const assert = require('node:assert/strict');
const fs = require('node:fs');
const path = require('node:path');
const test = require('node:test');
const vm = require('node:vm');

const script = fs.readFileSync(path.join(__dirname, '..', '..', 'main', 'resources', 'static', 'js', 'app.js'), 'utf8');

function element(properties = {}) {
    const listeners = {};
    return {
        ...properties,
        addEventListener(name, callback) { listeners[name] = callback; },
        dispatch(name) { listeners[name](); }
    };
}

function run({ images = [], inputs = [], buttons = [], byId = {} } = {}) {
    const document = {
        querySelectorAll(selector) {
            return ({
                '[data-pizza-image]': images,
                '[data-password-rules]': inputs,
                '[data-toggle-password]': buttons
            })[selector] || [];
        },
        getElementById(id) { return byId[id] || null; },
        addEventListener(name, callback) { document.listeners = { ...document.listeners, [name]: callback }; }
    };
    vm.runInNewContext(script, { document, TextEncoder });
    return document;
}

test('prepares pictures of cards added by a search', () => {
    const loaded = [];
    const image = element({ complete: true, naturalWidth: 100, classList: { add(name) { loaded.push(name); } } });
    run().listeners['cards:added']({ detail: { querySelectorAll: () => [image] } });
    assert.deepEqual(loaded, ['loaded']);
});

test('shows loaded local images and leaves placeholder on broken images', () => {
    const loaded = [];
    const image = element({ complete: true, naturalWidth: 100,
        classList: { add(name) { loaded.push(name); } }, remove() { throw new Error('removed valid image'); } });
    let removed = false;
    const broken = element({ complete: false, naturalWidth: 0,
        classList: { add() { throw new Error('showed broken image'); } }, remove() { removed = true; } });
    run({ images: [image, broken] });
    assert.deepEqual(loaded, ['loaded']);
    broken.dispatch('error');
    assert.equal(removed, true);
});

test('updates password checklist and show/hide control', () => {
    const states = {};
    const rules = { querySelector(selector) {
        const name = selector.match(/"([^"]+)"/)[1];
        return { classList: { toggle(_className, passed) { states[name] = passed; } } };
    } };
    const input = element({ value: '', type: 'password', closest() { return { querySelector() { return rules; } }; } });
    const attributes = {};
    const button = element({ dataset: { togglePassword: 'password' },
        setAttribute(name, value) { attributes[name] = value; } });
    run({ inputs: [input], buttons: [button], byId: { password: input } });
    input.value = 'Ábcdef1!';
    input.dispatch('input');
    assert.deepEqual(states, { length: true, bytes: true, upper: true, lower: true, digit: true, symbol: true });
    input.value = 'Aa1!' + 'é'.repeat(35);
    input.dispatch('input');
    assert.equal(states.bytes, false);
    input.value = 'Aa1!😀😀😀';
    input.dispatch('input');
    assert.equal(states.length, false);
    button.dispatch('click');
    assert.equal(input.type, 'text');
    assert.equal(attributes['aria-pressed'], 'true');
    button.dispatch('click');
    assert.equal(input.type, 'password');
});
