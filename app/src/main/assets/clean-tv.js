// Runs only in the TV document. No network calls, native bridge or persistent storage.
(() => {
    'use strict';
    if (window !== window.top || location.origin !== 'https://www.youtube.com'
            || !/^\/tv\/?$/.test(location.pathname) || window.__faderFilter) return;
    window.__faderFilter = true;

    // Drop dedicated ad entries before the virtual list computes positions.
    // Merely hiding a rendered tile leaves a blank, focusable slot on the TV.
    function sponsored(item) {
        return item && (item.adSlotRenderer || item.tvMastheadRenderer || item.promotedVideoRenderer);
    }

    function stripAds(data) {
        const pending = [data];
        while (pending.length) {
            const obj = pending.pop();
            if (!obj || typeof obj !== 'object') continue;
            if (Array.isArray(obj)) {
                for (let i = obj.length - 1; i >= 0; --i) {
                    if (sponsored(obj[i])) obj.splice(i, 1);
                    else pending.push(obj[i]);
                }
                continue;
            }
            if (obj.playabilityStatus || obj.streamingData || obj.videoDetails) {
                delete obj.playerAds;
                delete obj.adPlacements;
                delete obj.adSlots;
            }
            for (const key of Object.keys(obj)) {
                if (obj[key] && typeof obj[key] === 'object') pending.push(obj[key]);
            }
        }
        return data;
    }

    const hasAds = /"(?:playerAds|adPlacements|adSlots|adSlotRenderer|tvMastheadRenderer|promotedVideoRenderer)"\s*:/;
    const parse = JSON.parse;
    JSON.parse = function (text, reviver) {
        const result = parse.apply(this, arguments);
        if (reviver || typeof text !== 'string' || !hasAds.test(text)) {
            return result;
        }
        return stripAds(result);
    };
    if (typeof Response !== 'undefined') {
        const read = Response.prototype.json;
        Response.prototype.json = function () {
            const result = read.apply(this, arguments);
            return /^https:\/\/www\.youtube\.com\/youtubei\/v1\/(?:player|browse|search|next)(?:\?|$)/.test(this.url)
                ? result.then(stripAds) : result;
        };
    }
})();
