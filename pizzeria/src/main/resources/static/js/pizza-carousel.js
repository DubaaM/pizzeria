'use strict';

const pizzaRow = document.getElementById('pizza-row');
if (pizzaRow) {
    const SPEED = 40; // pixels per second
    const track = pizzaRow.querySelector('.pizza-track');
    const originals = [...track.children];
    const motion = window.matchMedia('(prefers-reduced-motion: reduce)');
    let copies = [];
    let before = null;

    // Pictures outside the screen must be ready before they move in.
    originals.forEach((item) => item.querySelectorAll('img').forEach((image) => image.setAttribute('loading', 'eager')));

    const addCopy = (original, first = false) => {
        const copy = original.cloneNode(true);
        copy.setAttribute('aria-hidden', 'true');
        copy.querySelectorAll('a').forEach((link) => link.setAttribute('tabindex', '-1'));
        copy.querySelectorAll('img').forEach((image) => image.classList.remove('loaded'));
        if (first) {
            copy.classList.add('pizza-slide-before');
            track.prepend(copy);
        } else {
            track.append(copy);
        }
        // app.js shows the picture when it is loaded.
        document.dispatchEvent(new CustomEvent('cards:added', { detail: copy }));
        return copy;
    };

    // The row holds the originals and this many copies of all of them.
    const setCopies = (count) => {
        copies.splice(count * originals.length).forEach((copy) => copy.remove());
        while (copies.length < count * originals.length) copies.push(addCopy(originals[copies.length % originals.length]));
    };

    const update = () => {
        if (motion.matches) {
            pizzaRow.classList.remove('is-moving');
            setCopies(0);
            if (before) before.remove();
            before = null;
            return;
        }
        if (!copies.length) setCopies(1);
        // The first pizza starts next to the edge fade, so the last one must be visible before it.
        if (!before) before = addCopy(originals[originals.length - 1], true);
        // From the first pizza to its copy, so the space after the last pizza is included.
        const width = copies[0].offsetLeft - originals[0].offsetLeft;
        if (width <= 0) return;
        // Few pizzas are repeated until they fill the row. The second half is the same as the first one.
        const repeats = Math.max(1, Math.ceil(pizzaRow.clientWidth / width));
        setCopies(repeats * 2 - 1);
        track.style.setProperty('--row-distance', `${repeats * width}px`);
        track.style.setProperty('--row-duration', `${repeats * width / SPEED}s`);
        pizzaRow.classList.add('is-moving');
    };

    // The keyboard can reach a pizza outside the screen, so the row is moved until the pizza stands next to the
    // edge fade. It waits there and continues from the same place. A mouse never stops it.
    let paused = null;
    pizzaRow.addEventListener('focusin', (event) => {
        const item = event.target.closest('.pizza-slide');
        if (!item || !pizzaRow.classList.contains('is-moving') || !event.target.matches(':focus-visible')) return;
        pizzaRow.scrollLeft = 0;
        paused = track.getAnimations()[0];
        if (!paused) return;
        paused.pause();
        paused.currentTime = (item.offsetLeft - originals[0].offsetLeft) / SPEED * 1000;
    });
    pizzaRow.addEventListener('focusout', () => {
        // With reduced motion switched on meanwhile there is nothing to continue.
        if (paused && pizzaRow.classList.contains('is-moving')) paused.play();
        paused = null;
    });
    // The browser itself may scroll the row to a focused or found pizza; the end of the row would then be empty.
    pizzaRow.addEventListener('scroll', () => {
        if (pizzaRow.classList.contains('is-moving')) pizzaRow.scrollLeft = 0;
    });

    motion.addEventListener('change', update);
    new ResizeObserver(update).observe(pizzaRow);
    update();
}
