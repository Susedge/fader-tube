// One short-lived pass over the TV's own profile chooser. Never inspect
// cookies, account storage, or the sign-in form. Do not click generic buttons.
(() => {
    'use strict';
    if (window !== window.top || location.origin !== 'https://www.youtube.com'
            || !/^\/tv\/?$/.test(location.pathname) || window.__faderCancelProfile) return;

    const events = ['keydown', 'pointerdown', 'touchstart', 'wheel', 'pagehide'];
    const deadline = performance.now() + 15000;
    let timer, candidate;
    function stop() {
        clearTimeout(timer);
        for (const type of events) window.removeEventListener(type, stop, true);
        document.removeEventListener('visibilitychange', stop);
        delete window.__faderCancelProfile;
    }

    function visible(el) {
        if (!el || el.closest('[hidden], [inert], [aria-hidden="true"]')) return false;
        const box = el.getBoundingClientRect();
        const style = getComputedStyle(el);
        return box.height > 0 && box.width > 0 && box.right > 0 && box.bottom > 0
            && box.left < innerWidth && box.top < innerHeight
            && style.visibility === 'visible' && style.opacity !== '0';
    }

    function savedProfile(tile) {
        if (!visible(tile) || tile.closest('[disabled], [aria-disabled="true"], [data-locked="true"], [data-signed-in="false"]')) return false;
        // The plus, guest, and Kids tiles also occur in the carousel. Only a
        // labelled account tile with a profile photo or account marker qualifies.
        const card = tile.closest('ytlr-carousel-account');
        const label = (tile.querySelector('ytlr-tile-metadata-renderer')?.innerText
            || tile.innerText || tile.getAttribute('aria-label') || '').trim();
        const hint = [label, tile.getAttribute('aria-label'), card?.getAttribute('aria-label')]
            .filter(Boolean).join(' ');
        if (!label || /^(?:\+|add\b|sign in\b|use another\b|switch account\b|manage\b|magdagdag\b|mag-sign in\b)/i.test(label)
                || /\b(?:guest|kids?|signed out|sign in required|locked|enter (?:a )?(?:pin|passcode)|bisita|mga bata)\b/i.test(hint)) return false;
        // A lock icon or a signed-out account hint isn't an active profile.
        if (tile.querySelector('ytlr-thumbnail-overlay-icon-renderer, [aria-disabled="true"], [data-locked="true"], [data-signed-in="false"]')) return false;
        const marker = card?.getAttribute('idomkey') || tile.getAttribute('idomkey') || '';
        if (/^(?:add_|guest|kid_|kids_)/i.test(marker)) return false;
        if (/^account:./.test(marker)) return true;
        const photo = tile.querySelector('ytlr-tile-header-renderer, yt-avatar-icon, ytlr-thumbnail-renderer') || tile;
        const avatar = /(?:^|\/\/)(?:yt3\.(?:ggpht|googleusercontent)\.com|lh\d+\.googleusercontent\.com)\//i;
        return [...photo.querySelectorAll('img')].some(img => avatar.test(img.currentSrc || img.src))
            || [photo, ...photo.querySelectorAll('[style*="background"]')]
                .some(el => avatar.test(getComputedStyle(el).backgroundImage));
    }

    function check() {
        if (document.hidden || performance.now() >= deadline) return stop();
        const picker = document.querySelector('ytlr-account-selector');
        if (picker) {
            const modal = document.activeElement?.closest('[role="dialog"], [role="alertdialog"]');
            if ((modal && !modal.contains(picker))
                    || document.activeElement?.matches('input, textarea, [contenteditable="true"]')
                    || [...document.querySelectorAll('ytlr-url-sign-in-renderer, input[type="password"], input[autocomplete="one-time-code"]')].some(visible)) return stop();
            const tile = [...picker.querySelectorAll('ytlr-tile-renderer')]
                .find(savedProfile);
            // Wait a render cycle for the list order and focus to settle.
            if (tile && tile === candidate) {
                // Different TV builds put focus either on the tile itself or
                // on a single-tile wrapper. Never activate a neighbouring tile.
                tile.focus({preventScroll:true});
                const wrapper = tile.closest('yt-focus-container, yt-focusable-container');
                if (!tile.contains(document.activeElement)) {
                    if (!wrapper || !picker.contains(wrapper)
                            || wrapper.querySelectorAll('ytlr-tile-renderer').length !== 1) return stop();
                    wrapper.focus({preventScroll:true});
                }
                const active = document.activeElement;
                if (!tile.isConnected || !(active === wrapper || tile.contains(active))
                        || !savedProfile(tile)) return stop();
                stop();
                for (const type of ['keydown','keyup']) {
                    active.dispatchEvent(new KeyboardEvent(type, {
                        key:'Enter', code:'Enter', keyCode:13, which:13, bubbles:true, cancelable:true
                    }));
                }
                return;
            }
            candidate = tile;
        } else {
            candidate = null;
            // The home shell can render before the chooser. Let it settle,
            // but do not wait through playback or an explicit sign-in flow.
            if (document.activeElement?.closest('ytlr-watch-default, ytlr-add-account, ytlr-url-sign-in-renderer')) return stop();
        }
        timer = setTimeout(check, 200);
    }

    window.__faderCancelProfile = stop;
    for (const type of events) window.addEventListener(type, stop, true);
    document.addEventListener('visibilitychange', stop);
    check();
})();
