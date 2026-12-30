'use strict';

const galleryGrid = document.getElementById('gallery-grid');
const galleryMore = document.getElementById('gallery-more');
if (galleryGrid && galleryMore) {
    const extraPhotos = [...galleryGrid.children].slice(6);
    if (extraPhotos.length > 0) {
        let open = false;
        const showExtra = (show) => {
            open = show;
            extraPhotos.forEach((item) => { item.hidden = !show; });
            galleryMore.textContent = show ? 'Zobraziť menej' : 'Zobraziť viac';
        };
        showExtra(false);
        galleryMore.hidden = false;
        galleryMore.addEventListener('click', () => {
            if (open) {
                // The page gets shorter above the button, so it is scrolled to keep the button where it was.
                const before = galleryMore.getBoundingClientRect().top;
                showExtra(false);
                window.scrollBy({ top: galleryMore.getBoundingClientRect().top - before, behavior: 'instant' });
                return;
            }
            showExtra(true);
            // The photo takes the place of the button, so it is already on the screen and nothing has to scroll.
            const photo = extraPhotos[0].querySelector('img');
            photo.tabIndex = -1;
            photo.focus({ preventScroll: true });
        });
    }
}
