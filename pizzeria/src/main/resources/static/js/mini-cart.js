'use strict';

{
    const CLOSE_AFTER = 5000;
    const UNKNOWN = 'Nepodarilo sa overiť, či bola pizza pridaná. Skontrolujte košík, skôr než to skúsite znova.';
    const panel = document.getElementById('mini-cart');
    const status = document.getElementById('mini-cart-status');
    const cartLink = document.getElementById('cart-link');
    let toast = null;
    let closePanel = () => {};
    let prepareForms = () => {};

    const showError = (message) => {
        if (toast) toast.remove();
        toast = document.createElement('div');
        toast.className = 'toast toast-error';
        toast.setAttribute('role', 'alert');
        const text = document.createElement('span');
        text.textContent = message;
        const close = document.createElement('button');
        close.type = 'button';
        close.className = 'toast-close';
        close.setAttribute('aria-label', 'Zavrieť');
        close.textContent = '×';
        const current = toast;
        close.addEventListener('click', () => current.remove());
        toast.append(text, close);
        document.querySelector('.toast-stack').append(toast);
    };

    // Restarting the class plays the short CSS animation again.
    const animate = (element) => {
        element.classList.remove('is-changed');
        void element.offsetWidth;
        element.classList.add('is-changed');
    };

    /** The window of one card with the size and the quantity. */
    const createWindow = (dialog, opener) => {
        const MIN = 1;
        const MAX = 20;
        const field = (name) => dialog.querySelector(`[data-size="${name}"]`);
        const form = dialog.querySelector('[data-add-to-cart]');
        const sizes = [...dialog.querySelectorAll('[name="variantId"]')];
        const minus = field('minus');
        const plus = field('plus');
        const price = field('price');
        let quantity = MIN;
        let loading = false;
        let shown = null;

        const selected = () => sizes.find((size) => size.checked);
        const choice = () => `variantId=${encodeURIComponent(selected().value)}&quantity=${quantity}`;

        const loadPrice = async (query) => {
            try {
                const response = await fetch(`${form.dataset.priceUrl}?${query}`, {
                    headers: { Accept: 'application/json', 'X-Requested-With': 'XMLHttpRequest' },
                    redirect: 'manual',
                    signal: AbortSignal.timeout(10000)
                });
                return response.ok ? (await response.json()).price : '–';
            } catch {
                return '–';
            }
        };
        // The server calculates the price. One request at a time, until the last choice is shown.
        const updatePrice = async () => {
            if (loading) return;
            loading = true;
            price.setAttribute('aria-busy', 'true');
            while (choice() !== shown) {
                const query = choice();
                const text = quantity === 1 ? selected().dataset.price : await loadPrice(query);
                if (query === choice() && price.textContent !== text) {
                    price.textContent = text;
                    animate(price);
                }
                shown = query;
            }
            price.removeAttribute('aria-busy');
            loading = false;
        };

        const setQuantity = (value) => {
            quantity = Math.min(MAX, Math.max(MIN, value));
            const focused = document.activeElement;
            field('quantity').value = String(quantity);
            field('count').textContent = String(quantity);
            minus.disabled = quantity <= MIN;
            plus.disabled = quantity >= MAX;
            // A disabled button loses the keyboard focus, so it moves to the other one.
            if (focused === minus && minus.disabled) plus.focus();
            if (focused === plus && plus.disabled) minus.focus();
            updatePrice();
        };

        const close = () => {
            if (!dialog.open) return;
            dialog.close();
            opener.focus();
        };
        const showError = (message) => { field('error').textContent = message; };
        const open = () => {
            showError('');
            sizes[0].checked = true;
            setQuantity(MIN);
            dialog.showModal();
            sizes[0].focus();
        };

        minus.addEventListener('click', () => setQuantity(quantity - 1));
        plus.addEventListener('click', () => setQuantity(quantity + 1));
        sizes.forEach((size) => size.addEventListener('change', updatePrice));
        field('close').addEventListener('click', close);
        // Escape. The browser would close the window too, but without returning the focus in every case.
        dialog.addEventListener('cancel', (event) => { event.preventDefault(); close(); });
        // The form fills the whole window, so the dialog itself is hit only on the background.
        // Closing waits for the whole click, otherwise a tap would also press the link under the window.
        let pressedOutside = false;
        dialog.addEventListener('pointerdown', (event) => { pressedOutside = event.target === dialog; });
        dialog.addEventListener('click', (event) => { if (pressedOutside && event.target === dialog) close(); });
        dialog.addEventListener('keydown', (event) => {
            if (event.key !== 'Tab') return;
            const items = [...dialog.querySelectorAll('button:not(:disabled), input:checked')];
            const edge = event.shiftKey ? items[0] : items.at(-1);
            if (document.activeElement !== edge) return;
            event.preventDefault();
            (event.shiftKey ? items.at(-1) : items[0]).focus();
        });
        return { form, opener, open, close, showError, isOpen: () => dialog.open };
    };

    // Cards of the offer. Without this script their link leads to the page of the pizza.
    let windows = [];
    const prepareLinks = (root) => root.querySelectorAll('[data-add-link]').forEach((link) => {
        const label = `Pridať do košíka: ${link.dataset.name}`;
        if (link.dataset.addLink === 'login') {
            link.setAttribute('href', link.dataset.login);
            link.setAttribute('aria-label', label);
            link.textContent = 'Pridať do košíka';
            return;
        }
        const dialog = link.closest('.pizza-card').querySelector('.size-dialog');
        if (!dialog || typeof dialog.showModal !== 'function') return;
        const button = document.createElement('button');
        button.type = 'button';
        button.className = link.className;
        button.setAttribute('aria-label', label);
        button.setAttribute('aria-haspopup', 'dialog');
        button.textContent = 'Pridať do košíka';
        const sizeWindow = createWindow(dialog, button);
        button.addEventListener('click', () => {
            closePanel();
            sizeWindow.open();
        });
        windows.push(sizeWindow);
        link.replaceWith(button);
    });
    prepareLinks(document);
    // menu.js replaces the cards while searching.
    document.addEventListener('cards:added', (event) => {
        windows = windows.filter((sizeWindow) => sizeWindow.form.isConnected);
        prepareLinks(event.detail);
        prepareForms(event.detail);
    });

    if (panel) {
        const field = (name) => panel.querySelector(`[data-mini="${name}"]`);
        let open = false;
        let timer = null;
        let hovered = false;
        let focused = false;
        let returnTo = null;
        let sending = false;
        let fromKeyboard = false;

        const close = () => {
            if (!open) return;
            open = false;
            clearTimeout(timer);
            const hadFocus = panel.contains(document.activeElement);
            panel.classList.remove('is-open');
            // The card with the button may have been replaced by a search meanwhile.
            if (hadFocus && returnTo) (returnTo.isConnected ? returnTo : cartLink).focus();
        };
        closePanel = close;
        // The panel stays while the mouse or the focus is on it.
        const restartTimer = () => {
            clearTimeout(timer);
            if (open && !hovered && !focused) timer = setTimeout(close, CLOSE_AFTER);
        };

        const showImage = (added) => {
            const image = document.createElement('img');
            image.alt = '';
            image.addEventListener('load', () => image.classList.add('loaded'));
            image.addEventListener('error', () => image.remove());
            image.src = added.image.startsWith('/') ? panel.dataset.base + added.image.slice(1) : added.image;
            const old = field('image').querySelector('img');
            if (old) old.remove();
            field('image').append(image);
        };

        const showCount = (count) => {
            let badge = cartLink.querySelector('.cart-count');
            if (!badge) {
                // An empty cart has no number.
                badge = document.createElement('span');
                badge.className = 'cart-count';
                cartLink.append(badge);
            }
            badge.textContent = String(count);
            animate(badge);
            cartLink.setAttribute('aria-label', `Košík, počet kusov: ${count}`);
        };

        const show = (added, keyboard, opener) => {
            for (const name of ['name', 'size', 'quantity', 'lineTotal', 'total']) {
                field(name).textContent = String(added[name]);
            }
            showImage(added);
            showCount(added.count);
            status.textContent = `Pridané do košíka: ${added.name}, ${added.size}. V košíku ${added.quantity} ks, spolu ${added.total} €.`;
            // Another window was opened while this pizza was being added; the panel would be behind it.
            if (windows.some((other) => other.isOpen())) return;
            returnTo = opener;
            panel.hidden = false;
            void panel.offsetWidth;
            panel.classList.add('is-open');
            open = true;
            // The panel is far from the button in the page, so the keyboard is taken to it.
            if (keyboard) field('cart').focus();
            restartTimer();
        };

        const send = async (form, submitter, keyboard) => {
            const sizeWindow = windows.find((candidate) => candidate.form === form);
            sending = true;
            form.setAttribute('aria-busy', 'true');
            let message = UNKNOWN;
            try {
                const body = new URLSearchParams(new FormData(form));
                const response = await fetch(form.getAttribute('action'), {
                    method: 'POST',
                    headers: { Accept: 'application/json', 'X-Requested-With': 'XMLHttpRequest' },
                    body,
                    redirect: 'manual',
                    signal: AbortSignal.timeout(10000)
                });
                // An expired session has no CSRF token and gives 403.
                if (response.type === 'opaqueredirect' || response.status === 401 || response.status === 403) {
                    window.location.assign(panel.dataset.login);
                    return;
                }
                if (response.status === 404) message = 'Táto pizza už nie je dostupná.';
                if (response.status === 400) message = 'Skontrolujte veľkosť a počet kusov.';
                if (response.status === 400) message = (await response.json()).message || message;
                if (!response.ok) throw new Error(`HTTP ${response.status}`);
                const added = await response.json();
                if (sizeWindow) sizeWindow.close();
                show(added, keyboard, sizeWindow ? sizeWindow.opener : submitter);
            } catch {
                // Nothing outside an open window can be seen or read.
                if (sizeWindow && sizeWindow.isOpen()) sizeWindow.showError(message);
                else showError(message);
            } finally {
                sending = false;
                form.removeAttribute('aria-busy');
            }
        };

        prepareForms = (root) => root.querySelectorAll('[data-add-to-cart]').forEach((form) => {
            // A click made by Enter or Space has detail 0. It comes just before the submit.
            form.addEventListener('click', (event) => { fromKeyboard = event.detail === 0; });
            form.addEventListener('submit', (event) => {
                event.preventDefault();
                // One request at a time, so a double click adds the pizza once.
                if (!sending) send(form, event.submitter, fromKeyboard);
            });
        });
        prepareForms(document);

        // A tap also sends mouse events, but no leave, so only a real mouse counts.
        panel.addEventListener('pointerenter', (event) => {
            hovered = event.pointerType === 'mouse';
            restartTimer();
        });
        panel.addEventListener('pointerleave', () => { hovered = false; restartTimer(); });
        panel.addEventListener('focusin', () => { focused = true; restartTimer(); });
        panel.addEventListener('focusout', (event) => {
            focused = panel.contains(event.relatedTarget);
            restartTimer();
        });
        field('close').addEventListener('click', close);
        field('continue').addEventListener('click', (event) => {
            // On a page with the offer it is enough to close the panel.
            if (!document.querySelector('.pizza-grid')) return;
            event.preventDefault();
            close();
        });
        document.addEventListener('pointerdown', (event) => {
            if (open && !panel.contains(event.target)) close();
        });
        document.addEventListener('keydown', (event) => {
            if (event.key === 'Escape') close();
        });
    }
}
