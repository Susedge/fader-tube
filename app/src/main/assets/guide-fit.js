// Keep the YouTube TV sidebar in its own safe area. Never resize the page or player.
(() => {
    'use strict';
    if (window !== window.top || location.origin !== 'https://www.youtube.com'
            || !/^\/tv\/?$/.test(location.pathname) || window.__faderGuideFit) return;
    window.__faderGuideFit = true;

    const selector = 'ytlr-guide-response';
    let guide, group, applied = 0, frame = 0;
    const changes = new MutationObserver(schedule);
    const sizes = window.ResizeObserver && new ResizeObserver(schedule);

    function schedule() {
        if (!frame) frame = requestAnimationFrame(fit);
    }

    function move(target, offset) {
        // The site's own transform animates the drawer horizontally. Keep it intact.
        if (group && group !== target && applied) group.style.removeProperty('translate');
        group = target;
        applied = offset;
        if (offset) target.style.translate = '0px ' + offset + 'px';
        else target.style.removeProperty('translate');
    }

    function fit() {
        frame = 0;
        const next = document.querySelector(selector);
        if (next !== guide) {
            changes.disconnect();
            sizes?.disconnect();
            if (group && applied) group.style.removeProperty('translate');
            group = null;
            applied = 0;
            guide = next;
            if (guide) {
                changes.observe(guide, {childList: true, subtree: true});
                sizes?.observe(guide);
            }
        }
        if (!guide || !guide.getBoundingClientRect().width) return;

        const buttons = [...guide.querySelectorAll('ytlr-button, yt-button-container, [role="menuitem"]')]
            .filter(el => el.getBoundingClientRect().height > 0);
        if (buttons.length < 2) return;
        const first = buttons[0], last = buttons[buttons.length - 1];
        // Move the common row wrapper, not the backdrop, focus target or page.
        let target = first.parentElement;
        while (target && !target.contains(last)) target = target.parentElement;
        if (!target || !guide.contains(target)) return;

        const viewport = window.visualViewport;
        const height = viewport ? viewport.height : innerHeight;
        const top = viewport ? viewport.offsetTop : 0;
        const bottom = top + height;
        const old = target === group && target.style.translate ? applied : 0;
        const start = first.getBoundingClientRect().top - old;
        const end = last.getBoundingClientRect().bottom - old;
        if (end <= top || start >= bottom || end <= start) return;

        // Use a 5% margin where space permits. For a tall, scrollable menu,
        // only correct the focused row rather than fighting YouTube's scrolling.
        let low = start, high = end;
        if (end - start > height) {
            const focused = buttons.find(el => el.contains(document.activeElement));
            if (!focused) return;
            const box = focused.getBoundingClientRect();
            low = box.top - old;
            high = box.bottom - old;
        }
        const margin = Math.max(0, Math.min(height * .05, (height - (high - low)) / 2));
        const offset = Math.round(Math.max(top + margin - low, Math.min(0, bottom - margin - high)));
        if (offset !== old || (target !== group && applied)) move(target, offset);
    }

    document.addEventListener('focusin', e => {
        if (!guide?.isConnected || e.target.closest?.(selector)) schedule();
    });
    document.addEventListener('transitionend', e => {
        if (e.target.closest?.(selector)) schedule();
    });
    // Focusing a profile can pan an overflow-hidden ancestor after focusin.
    // Observe that movement without scrolling the page or its content rails.
    document.addEventListener('scroll', e => {
        if (guide && (e.target === document || e.target.contains?.(guide) || guide.contains(e.target))) schedule();
    }, {capture: true, passive: true});
    window.addEventListener('resize', schedule);
    window.addEventListener('pageshow', schedule);
    window.addEventListener('hashchange', schedule);
    window.visualViewport?.addEventListener('resize', schedule);
    window.visualViewport?.addEventListener('scroll', schedule);
    schedule();
})();
