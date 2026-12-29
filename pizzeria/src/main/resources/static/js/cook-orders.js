'use strict';

const cookBoard = document.getElementById('cook-orders');
if (cookBoard) {
    const INTERVAL = 10000;
    const { pageUrl, dataUrl } = cookBoard.dataset;
    const statusText = document.getElementById('cook-orders-status');
    const readyText = statusText.textContent;
    let lastData = null;

    // Orders contain text written by customers, so it is only ever set through textContent.
    const createCard = (template, order) => {
        const card = template.content.firstElementChild.cloneNode(true);
        card.querySelector('[data-id]').textContent = order.id;
        card.querySelector('[data-created]').textContent = order.createdAt;
        card.querySelector('[data-items]').replaceChildren(...order.items.map((item) => {
            const row = document.createElement('li');
            const name = document.createElement('span');
            const quantity = document.createElement('strong');
            name.textContent = `${item.name} · ${item.size}`;
            quantity.textContent = `${item.quantity} ×`;
            row.append(name, quantity);
            return row;
        }));
        const note = card.querySelector('[data-note]');
        note.textContent = order.note || '';
        note.hidden = !order.note;
        const form = card.querySelector('form');
        form.setAttribute('action', form.getAttribute('action').replace('/orders/0/', `/orders/${Number(order.id)}/`));
        return card;
    };

    const renderList = (name, orders) => {
        const template = document.getElementById(`${name}-template`);
        document.getElementById(`${name}-list`).replaceChildren(...orders.map((order) => createCard(template, order)));
        document.getElementById(`${name}-empty`).hidden = orders.length > 0;
    };

    const refresh = async () => {
        try {
            // X-Requested-With keeps Spring Security from returning to the JSON address after the login.
            const response = await fetch(dataUrl, {
                headers: { Accept: 'application/json', 'X-Requested-With': 'XMLHttpRequest' },
                cache: 'no-store',
                redirect: 'manual',
                signal: AbortSignal.timeout(INTERVAL)
            });
            // Expired session: opening the page leads to the login and then back here.
            if (response.type === 'opaqueredirect' || response.status === 401 || response.status === 403) {
                window.location.assign(pageUrl);
                return;
            }
            if (!response.ok) throw new Error(`HTTP ${response.status}`);
            const data = await response.text();
            // An unchanged list is left alone, so the focus and a started click are not lost.
            if (data !== lastData) {
                const board = JSON.parse(data);
                renderList('mine', board.mine);
                renderList('available', board.available);
                lastData = data;
            }
            statusText.textContent = readyText;
        } catch {
            statusText.textContent = 'Zoznam sa nepodarilo obnoviť. Skúsime to znova o 10 sekúnd.';
        }
        setTimeout(refresh, INTERVAL);
    };
    setTimeout(refresh, INTERVAL);
}
