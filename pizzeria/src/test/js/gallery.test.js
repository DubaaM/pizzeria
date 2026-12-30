'use strict';

const assert = require('node:assert/strict');
const fs = require('node:fs');
const path = require('node:path');
const test = require('node:test');
const vm = require('node:vm');

const script = fs.readFileSync(path.join(__dirname, '..', '..', 'main', 'resources', 'static', 'js', 'gallery.js'), 'utf8');

function setup(count = 9, withGallery = true) {
    const log = [];
    const items = Array.from({ length: count }, (_, index) => {
        const image = {
            tabIndex: undefined,
            focus(options) { log.push({ focused: index + 1, options, visible: !items[index].hidden, tabIndex: image.tabIndex }); }
        };
        return { hidden: false, image, querySelector: (selector) => (selector === 'img' ? image : null) };
    });
    const button = {
        hidden: true, textContent: 'Zobraziť viac',
        addEventListener(type, listener) { if (type === 'click') this.click = listener; },
        // Each row of three photos is 100 px high.
        getBoundingClientRect: () => ({ top: items.filter((item) => !item.hidden).length / 3 * 100 })
    };
    const elements = withGallery ? { 'gallery-grid': { children: items }, 'gallery-more': button } : {};
    vm.runInNewContext(script, {
        document: { getElementById: (id) => elements[id] ?? null },
        window: { scrollBy(options) { log.push({ scrolled: options.top, behavior: options.behavior }); } }
    });
    return { items, button, log, visible: () => items.filter((item) => !item.hidden).length };
}

test('shows the first six photos and the button', () => {
    const { items, button, visible } = setup();
    assert.equal(visible(), 6);
    assert.deepEqual(items.map((item) => item.hidden), [...Array(6).fill(false), ...Array(3).fill(true)]);
    assert.equal(button.hidden, false);
    assert.equal(button.textContent, 'Zobraziť viac');
});

test('the button opens and closes the gallery again and again', () => {
    const { button, visible } = setup();
    for (let i = 0; i < 2; i++) {
        button.click();
        assert.equal(visible(), 9);
        assert.equal(button.textContent, 'Zobraziť menej');
        button.click();
        assert.equal(visible(), 6);
        assert.equal(button.textContent, 'Zobraziť viac');
        assert.equal(button.hidden, false);
    }
});

test('closing keeps the button in its place on the screen and does not move focus', () => {
    const { button, log } = setup();
    button.click();
    log.length = 0;
    button.click();
    assert.deepEqual(log, [{ scrolled: -100, behavior: 'instant' }]);
});

test('focus moves to the first new photo without scrolling', () => {
    const { button, log } = setup();
    button.click();
    assert.equal(log.length, 1);
    assert.equal(log[0].focused, 7);
    assert.equal(log[0].visible, true);
    assert.equal(log[0].tabIndex, -1);
    assert.equal(log[0].options.preventScroll, true);
});

test('there is no button when nothing is hidden', () => {
    const { button, visible } = setup(6);
    assert.equal(visible(), 6);
    assert.equal(button.hidden, true);
});

test('does nothing on a page without the gallery', () => {
    assert.doesNotThrow(() => setup(9, false));
});
