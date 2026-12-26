'use strict';

const assert = require('node:assert/strict');
const fs = require('node:fs');
const path = require('node:path');
const vm = require('node:vm');

const root = path.resolve(__dirname, '../..');
const script = fs.readFileSync(path.join(root, 'src/main/resources/static/js/site-video-volume.js'), 'utf8');
const applied = [];
const stateHandlers = [];
const player = {
    setVolume(volume) { applied.push(volume); },
    playVideo() {}
};
const iframe = { src: 'https://www.youtube.com/embed/example0001?rel=0&enablejsapi=1' };
const window = {
    YT: {
        Player: class {
            constructor(element, config) {
                assert.equal(element, iframe);
                stateHandlers.push(config.events.onStateChange);
                config.events.onReady({ target: player });
            }
        }
    }
};
const document = { querySelectorAll: () => [iframe] };

vm.runInNewContext(script, { window, document, Promise });

const onState = () => {};
Promise.all([
    window.SiteVideoVolume.attachYouTube(iframe, 91),
    window.SiteVideoVolume.attachYouTube(iframe, onState)
]).then(([first, second]) => {
    assert.equal(first, player);
    assert.equal(second, player);
    assert.deepEqual(stateHandlers, [undefined, undefined, onState], '함수가 아닌 두 번째 인자는 onStateChange로 넘기지 않아야 합니다.');
    assert.deepEqual(applied, [15, 15, 15], '각 신규 플레이어는 기본 음량이 15%여야 합니다.');
    player.setVolume(65);
    assert.equal(applied.at(-1), 65, '이용자가 바꾼 음량을 다시 강제하지 않아야 합니다.');
    console.log('기본 영상 음량 15% 테스트 통과');
}).catch((error) => {
    console.error(error);
    process.exitCode = 1;
});
