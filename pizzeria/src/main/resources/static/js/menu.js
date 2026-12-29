'use strict';

// Search and categories without reloading the page. Without this script the form and the links do the same.
{
    const DELAY = 300;
    const TIMEOUT = 10000;
    const form = document.getElementById('menu-search');
    const input = document.getElementById('search');
    const results = document.getElementById('menu-results');
    const count = document.getElementById('menu-count');
    const error = document.getElementById('menu-error');
    const chips = [...document.querySelectorAll('[data-tag]')];

    const menuUrl = (search, tag) => {
        const query = new URLSearchParams();
        if (search) query.set('search', search);
        if (tag) query.set('tag', tag);
        const text = query.toString();
        return form.getAttribute('action') + (text ? `?${text}` : '');
    };
    const url = () => menuUrl(input.value.trim(), tag);

    let tag = chips.find((chip) => chip.getAttribute('aria-current') === 'true')?.dataset.tag || '';
    let shown = url();
    let typing = null;
    let latest = 0;
    let request = null;

    const updateChips = () => chips.forEach((chip) => {
        const selected = chip.dataset.tag === tag;
        chip.classList.toggle('selected', selected);
        if (selected) chip.setAttribute('aria-current', 'true');
        else chip.removeAttribute('aria-current');
        chip.setAttribute('href', menuUrl(input.value.trim(), chip.dataset.tag));
    });

    const show = (loaded) => {
        const hadFocus = results.contains(document.activeElement);
        results.replaceChildren(...loaded.childNodes);
        results.classList.add('is-new');
        count.textContent = `Počet nájdených pízz: ${loaded.dataset.count}`;
        // app.js and mini-cart.js prepare the new cards.
        document.dispatchEvent(new CustomEvent('cards:added', { detail: results }));
        if (hadFocus) results.focus();
    };

    const load = async () => {
        clearTimeout(typing);
        const wanted = url();
        // Only the newest request may change the page.
        const number = ++latest;
        if (request) request.abort();
        request = null;
        error.textContent = '';
        updateChips();
        if (wanted === shown) {
            results.removeAttribute('aria-busy');
            return;
        }
        results.setAttribute('aria-busy', 'true');
        const controller = new AbortController();
        request = controller;
        const timeout = setTimeout(() => controller.abort(), TIMEOUT);
        try {
            const response = await fetch(wanted, {
                headers: { Accept: 'text/html', 'X-Requested-With': 'XMLHttpRequest' },
                signal: controller.signal
            });
            if (!response.ok) throw new Error(`HTTP ${response.status}`);
            const page = new DOMParser().parseFromString(await response.text(), 'text/html');
            const loaded = page.getElementById('menu-results');
            if (!loaded) throw new Error('No results');
            // The card of an open size window must stay until the window is closed.
            const open = results.querySelector('dialog[open]');
            if (open) await new Promise((resolve) => open.addEventListener('close', resolve, { once: true }));
            if (number !== latest) return;
            show(loaded);
            shown = wanted;
        } catch {
            if (number === latest) error.textContent = 'Ponuku sa nepodarilo načítať. Skúste to znova.';
        } finally {
            clearTimeout(timeout);
            if (number === latest) results.removeAttribute('aria-busy');
        }
    };

    // Typing changes the address in place, a category is a new step for the Back button.
    const search = () => {
        history.replaceState(null, '', url());
        load();
    };
    const choose = (value) => {
        const before = url();
        tag = value;
        if (url() !== before) history.pushState(null, '', url());
        load();
    };

    input.addEventListener('input', () => {
        clearTimeout(typing);
        typing = setTimeout(search, DELAY);
    });
    form.addEventListener('submit', (event) => {
        event.preventDefault();
        clearTimeout(typing);
        search();
    });
    const plainClick = (event) => event.button === 0 && !event.ctrlKey && !event.metaKey && !event.shiftKey && !event.altKey;
    chips.forEach((chip) => chip.addEventListener('click', (event) => {
        if (!plainClick(event)) return;
        event.preventDefault();
        choose(chip.dataset.tag);
    }));
    results.addEventListener('click', (event) => {
        if (!event.target.closest('[data-menu-reset]') || !plainClick(event)) return;
        event.preventDefault();
        tag = '';
        input.value = '';
        history.pushState(null, '', url());
        load();
    });
    window.addEventListener('popstate', () => {
        const query = new URLSearchParams(window.location.search);
        input.value = query.get('search') || '';
        const wanted = query.get('tag') || '';
        // An unknown category is ignored, the same as on the server.
        tag = chips.some((chip) => chip.dataset.tag === wanted) ? wanted : '';
        load();
    });
}
