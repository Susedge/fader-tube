// Run with node --test tools/*.test.mjs. No browser, sign-in or network required.
import { test } from 'node:test';
import assert from 'node:assert/strict';
import { readFileSync } from 'node:fs';
import vm from 'node:vm';

const script = readFileSync(new URL('../app/src/main/assets/guide-fit.js', import.meta.url), 'utf8');

function sidebar({start = -14, end = 418, height = 551, origin = 'https://www.youtube.com', path = '/tv'} = {}) {
    let dirty, frame, count = 0;
    const events = {};
    const listen = (type, fn) => { events[type] = fn; };
    const style = {
        transform: 'translateX(-16px)',
        removeProperty(name) { delete this[name]; }
    };
    const offset = () => parseFloat(style.translate?.split(' ')[1]) || 0;
    const box = {start, end, width: 260};
    const group = {style, contains: el => rows.includes(el)};
    const row = y => ({
        parentElement: group, contains(el) { return el === this; },
        getBoundingClientRect() { return {top:y()+offset(), bottom:y()+offset()+40, height:40}; }
    });
    const rows = [row(()=>box.start), row(()=>box.start+46), row(()=>box.end-40)];
    const guide = {
        isConnected:true, contains: el=>el===group,
        querySelectorAll: () => rows,
        getBoundingClientRect: () => ({width:box.width})
    };
    const document = {
        activeElement: rows[0],
        querySelector: selector => {
            assert.equal(selector, 'ytlr-guide-response');
            return guide;
        },
        addEventListener(type, fn) { events['document:' + type] = fn; }
    };
    const win = {
        innerHeight:height, addEventListener:listen,
        visualViewport:{height, offsetTop:0, addEventListener:listen}
    };
    win.top = win;
    const ctx = vm.createContext({
        document, window:win, location:{origin,pathname:path},
        requestAnimationFrame(fn){ frame=fn;return ++count; },
        MutationObserver:class {
            constructor(fn){dirty=fn;}
            observe(target){assert.equal(target,guide);}
            disconnect(){}
        }
    });
    function install(){vm.runInContext(script,ctx);}
    function flush(){const callback=frame;frame=null;callback?.();}
    install();flush();
    return {style,box,rows,events,document,win,offset,install,flush,
        changed:()=>{dirty();flush();}, count:()=>count};
}

test('a clipped profile on a 720p TV is moved into view, leaving room for Settings', ()=>{
    const page=sidebar();
    assert.equal(page.offset(),42);
    assert.ok(page.rows[0].getBoundingClientRect().top>=27);
    assert.ok(page.rows[2].getBoundingClientRect().bottom<=524);
    assert.equal(page.style.transform,'translateX(-16px)');
    page.install();
    page.events.resize();page.events.resize();page.changed();
    assert.equal(page.count(),2);
    assert.equal(page.offset(),42);
});

test('a correctly laid out sidebar is unchanged and stale corrections are removed', ()=>{
    const page=sidebar({start:32,end:462});
    assert.equal(page.style.translate,undefined);
    page.box.start=-20;page.changed();
    assert.equal(page.offset(),48);
    page.box.start=32;page.changed();
    assert.equal(page.style.translate,undefined);
});

test('bottom overflow and tight spacing use the available room only', ()=>{
    assert.equal(sidebar({start:90,end:575}).offset(),-52);
    assert.equal(sidebar({start:-10,end:531}).offset(),15);
});

test('visual viewport, focused rows in long lists and transitions are respected', ()=>{
    const page=sidebar({start:-18,end:780});
    assert.equal(page.offset(),46);
    page.document.activeElement=page.rows[2];
    page.events['document:focusin']({target:{closest:()=>true}});page.flush();
    assert.equal(page.offset(),-257);
    page.box.start=0;page.box.end=455;
    page.win.visualViewport.offsetTop=12;
    page.events.scroll();page.flush();
    assert.equal(page.offset(),40);
    page.box.width=0;page.box.start=-80;page.changed();
    assert.equal(page.offset(),40);
});

test('corrects focus-induced panning, ignoring unrelated video rails', ()=>{
    const page=sidebar();
    page.box.start=-38;
    page.events['document:scroll']({target:{}});
    page.flush();
    assert.equal(page.count(),1);
    page.events['document:scroll']({target:page.document});
    page.flush();
    assert.equal(page.offset(),66);
});

test('never installs on other sites or outside the TV page', ()=>{
    assert.equal(sidebar({origin:'https://www.youtube.com.example'}).count(),0);
    assert.equal(sidebar({path:'/watch'}).count(),0);
});
