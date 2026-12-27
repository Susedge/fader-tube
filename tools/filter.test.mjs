// Run with node --test tools/filter.test.mjs. Only synthetic data; no network.
import { test } from 'node:test';
import assert from 'node:assert/strict';
import { readFileSync } from 'node:fs';
import vm from 'node:vm';

const script = readFileSync(new URL('../app/src/main/assets/clean-tv.js', import.meta.url), 'utf8');
function browser(pathname = '/tv', origin = 'https://www.youtube.com') {
    const context = vm.createContext({location: {pathname, origin}});
    vm.runInContext('globalThis.window = globalThis; window.top = window;', context);
    vm.runInContext('class Response { async json() { return this.payload; } }', context);
    vm.runInContext(script, context);
    return context;
}
function parse(data, ctx = browser()) {
    ctx.input = JSON.stringify(data);
    return JSON.parse(vm.runInContext('JSON.stringify(JSON.parse(input))', ctx));
}

test('filters only top-level TV documents and installs once', () => {
    assert.equal(browser('/watch').__faderFilter, undefined);
    assert.equal(browser('/tv', 'https://www.youtube.com.example').__faderFilter, undefined);
    const ctx = browser('/tv/');
    const first = vm.runInContext('JSON.parse', ctx);
    assert.equal(ctx.__faderFilter, true);
    vm.runInContext(script, ctx);
    assert.equal(vm.runInContext('JSON.parse', ctx), first);
});

test('removes sponsored shelf items, not neighbouring videos or their descriptions', () => {
    const video = {tileRenderer: {title: 'Sponsored by my family', text: 'adSlotRenderer'}};
    const ad = {adSlotRenderer: {type: 'promo'}};
    const list = {contents: {sectionListRenderer: {contents: [ad, {shelfRenderer: {
        content: {horizontalListRenderer: {items: [ad, video, ad, ad, video]}}
    }}]}}};
    const result = parse(list).contents.sectionListRenderer.contents;
    assert.equal(result.length, 1);
    assert.deepEqual(result[0].shelfRenderer.content.horizontalListRenderer.items, [video, video]);
});

test('retains normal playback metadata and non-player properties', () => {
    const player = {playabilityStatus: {status: 'OK'}, streamingData: {url: 'sample'}, videoDetails: {id: 23}};
    const input = {nested: {playerResponse: {...player, adPlacements: [1], playerAds: [1], adSlots: [2]}}};
    assert.deepEqual(parse(input).nested.playerResponse, player);
    assert.deepEqual(parse({adSlots: 'a setting'}), {adSlots: 'a setting'});
    const challenge = {playabilityStatus: {status: 'LOGIN_REQUIRED', reason: 'Please sign in'}};
    assert.deepEqual(parse(challenge), challenge);
});

test('filters site feed responses only; no changes to unrelated responses', async () => {
    for (const [path, count] of [['browse?x=1', 0], ['search', 0], ['player', 0], ['other', 1]]) {
        const ctx = browser();
        ctx.url = 'https://www.youtube.com/youtubei/v1/' + path;
        const result = await vm.runInContext(
            'Object.assign(new Response(), {url, payload: [{adSlotRenderer:{}}]}).json()', ctx);
        assert.equal(result.length, count);
    }
});

test('preserves JSON error handling and custom revivers', () => {
    const ctx = browser();
    assert.throws(() => vm.runInContext("JSON.parse('{')", ctx), {name: 'SyntaxError'});
    ctx.input = '[{"adSlotRenderer":{}}]';
    assert.equal(vm.runInContext('JSON.parse(input, (k,v) => v).length', ctx), 1);
});
