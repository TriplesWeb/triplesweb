const assert = require('node:assert/strict');
const fs = require('node:fs');
const path = require('node:path');
const test = require('node:test');
const vm = require('node:vm');

const resources = path.resolve(__dirname, '../../src/main/resources');
const script = fs.readFileSync(path.join(resources, 'static/js/media-social-player.js'), 'utf8');

function videoElement() {
    return Object.assign(new EventTarget(), {
        volume: 1,
        muted: false,
        pause() {},
        removeAttribute() {},
        load() {}
    });
}

function loadPlayer(detail = null) {
    const window = {};
    const document = {
        querySelector(selector) {
            assert.equal(selector, '[data-social-detail] video');
            return detail;
        },
        createElement(tag) {
            assert.equal(tag, 'video');
            return videoElement();
        }
    };
    vm.runInNewContext(script, { document, window });
    return window.MediaSocialPlayer;
}

function assertInitialVolumeAndUserAdjustment(video) {
    assert.equal(video.volume, 0.2);
    assert.equal(video.muted, false);
    video.volume = 0.65;
    video.dispatchEvent(new Event('play'));
    video.dispatchEvent(new Event('playing'));
    assert.equal(video.volume, 0.65);
}

test('재생 창은 영상을 열 때마다 음량 20%로 시작한다', () => {
    const player = loadPlayer();
    const container = {
        children: [],
        querySelector(selector) {
            assert.equal(selector, 'video');
            return this.children[0];
        },
        replaceChildren() {
            this.children = [];
        },
        append(child) {
            this.children.push(child);
        }
    };
    player.mount(container, { videoUrl: '/first.mp4' });
    assertInitialVolumeAndUserAdjustment(container.children[0]);
    player.mount(container, { videoUrl: '/next.mp4' });
    assertInitialVolumeAndUserAdjustment(container.children[0]);
});

test('소셜 상세는 공통 스크립트로 열린 영상의 음량을 한 번만 초기화한다', () => {
    const template = fs.readFileSync(path.join(resources, 'templates/archive/media_detail.mustache'), 'utf8');
    assert.match(template, /data-social-detail[^>]*>\s*{{#videoUrl}}<video /);
    assert.match(template, /<script src="[^"]*\/js\/media-social-player\.js[^"]*" defer>/);

    const first = videoElement();
    loadPlayer(first);
    assertInitialVolumeAndUserAdjustment(first);
    const next = videoElement();
    loadPlayer(next);
    assertInitialVolumeAndUserAdjustment(next);
});
