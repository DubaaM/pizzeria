'use strict';

const siteHeader = document.getElementById('site-header');
if (siteHeader) {
    const links = [...siteHeader.querySelectorAll('[data-nav]')];
    const pill = document.getElementById('nav-pill');

    // The longest matching address wins, so /orders/checkout belongs to the cart and /orders to the profile.
    const page = window.location.pathname;
    let current = null;
    let longest = 0;
    links.forEach((link) => {
        [link.getAttribute('href'), link.dataset.also].filter(Boolean).forEach((address) => {
            const path = address.split(/[;?#]/)[0];
            if ((page === path || page.startsWith(`${path}/`)) && path.length > longest) {
                current = link;
                longest = path.length;
            }
        });
    });
    if (current) current.setAttribute('aria-current', 'page');

    const movePill = (link) => {
        pill.classList.toggle('is-visible', Boolean(link));
        if (!link) return;
        pill.style.width = `${link.offsetWidth}px`;
        pill.style.height = `${link.offsetHeight}px`;
        pill.style.transform = `translate(${link.offsetLeft}px, ${link.offsetTop}px)`;
    };
    links.forEach((link) => {
        link.addEventListener('mouseenter', () => movePill(link));
        link.addEventListener('focus', () => movePill(link));
        link.addEventListener('mouseleave', () => movePill(current));
        link.addEventListener('blur', () => movePill(current));
    });

    // At the top the header has no background. Without this script the glass background simply stays.
    let menuOpen = false;
    const updateHeader = () => siteHeader.classList.toggle('is-top', window.scrollY <= 8 && !menuOpen);
    const refresh = () => {
        updateHeader();
        movePill(current);
    };
    window.addEventListener('scroll', updateHeader, { passive: true });
    window.addEventListener('resize', refresh);
    window.addEventListener('load', refresh);
    refresh();
    // Phones: the links move to a panel opened by the hamburger button.
    const menuButton = document.getElementById('menu-toggle');
    const menu = document.getElementById('main-menu');
    if (menuButton && menu) {
        const setMenu = (open) => {
            menuOpen = open;
            siteHeader.classList.toggle('is-open', open);
            menuButton.setAttribute('aria-expanded', String(open));
            menuButton.setAttribute('aria-label', open ? 'Zavrieť menu' : 'Otvoriť menu');
            updateHeader();
        };
        menuButton.addEventListener('click', (event) => {
            setMenu(!menuOpen);
            // The links are before the button in the page, so the keyboard (detail 0) is taken to the first one.
            if (menuOpen && event.detail === 0) menu.querySelector('a').focus();
        });
        menu.addEventListener('click', (event) => {
            if (event.target.closest('a')) setMenu(false);
        });
        document.addEventListener('keydown', (event) => {
            if (event.key !== 'Escape' || !menuOpen) return;
            setMenu(false);
            menuButton.focus();
        });
        document.addEventListener('pointerdown', (event) => {
            if (menuOpen && !menu.contains(event.target) && !menuButton.contains(event.target)) setMenu(false);
        });
        siteHeader.addEventListener('focusout', (event) => {
            if (menuOpen && event.relatedTarget && !siteHeader.contains(event.relatedTarget)) setMenu(false);
        });
        window.matchMedia('(min-width: 768px)').addEventListener('change', () => { if (menuOpen) setMenu(false); });
        siteHeader.classList.add('has-menu');
        menuButton.hidden = false;
    }
    // Transitions start only now, so nothing moves while the page is being opened.
    window.requestAnimationFrame(() => window.requestAnimationFrame(() => siteHeader.classList.add('is-ready')));
}

const preparePizzaImages = (root) => root.querySelectorAll('[data-pizza-image]').forEach((image) => {
    const show = () => {
        if (image.naturalWidth > 0) image.classList.add('loaded');
    };
    image.addEventListener('load', show);
    image.addEventListener('error', () => image.remove());
    if (image.complete) {
        if (image.naturalWidth > 0) show();
        else image.remove();
    }
});
preparePizzaImages(document);
// menu.js replaces the cards while searching.
document.addEventListener('cards:added', (event) => preparePizzaImages(event.detail));

document.querySelectorAll('[data-toggle-password]').forEach((button) => {
    const input = document.getElementById(button.dataset.togglePassword);
    if (!input) return;
    button.addEventListener('click', () => {
        const show = input.type === 'password';
        input.type = show ? 'text' : 'password';
        button.textContent = show ? 'Skryť' : 'Zobraziť';
        button.setAttribute('aria-pressed', String(show));
    });
});

document.querySelectorAll('[data-password-rules]').forEach((input) => {
    const rules = input.closest('.field').querySelector('.password-rules');
    const update = () => {
        const value = input.value;
        const checks = {
            length: [...value].length >= 8,
            bytes: new TextEncoder().encode(value).length <= 72,
            upper: /\p{Uppercase}/u.test(value),
            lower: /\p{Lowercase}/u.test(value),
            digit: /\p{Decimal_Number}/u.test(value),
            symbol: /[\p{P}\p{S}]/u.test(value)
        };
        Object.entries(checks).forEach(([name, passed]) => {
            rules.querySelector(`[data-rule="${name}"]`).classList.toggle('passed', passed);
        });
    };
    input.addEventListener('input', update);
    update();
});

document.querySelectorAll('.toast-close').forEach((button) => {
    button.addEventListener('click', () => button.closest('.toast').remove());
});

const dialog = document.getElementById('confirm-dialog');
if (dialog && typeof dialog.showModal === 'function') {
    let pendingForm = null;
    let submitter = null;
    document.querySelectorAll('form[data-confirm]').forEach((form) => {
        form.addEventListener('submit', (event) => {
            event.preventDefault();
            pendingForm = form;
            submitter = event.submitter;
            document.getElementById('confirm-message').textContent = form.dataset.confirm;
            dialog.showModal();
        });
    });
    dialog.querySelector('[data-dialog-cancel]').addEventListener('click', () => dialog.close());
    dialog.querySelector('[data-dialog-confirm]').addEventListener('click', () => {
        const form = pendingForm;
        const button = submitter;
        dialog.close();
        if (form) {
            if (button && button.name) {
                const hidden = document.createElement('input');
                hidden.type = 'hidden';
                hidden.name = button.name;
                hidden.value = button.value;
                form.appendChild(hidden);
            }
            HTMLFormElement.prototype.submit.call(form);
        }
    });
    dialog.addEventListener('close', () => { pendingForm = null; submitter = null; });
}
