const sky = document.querySelector('#sky');
const toggle = document.querySelector('#toggle');
const reduced = matchMedia('(prefers-reduced-motion: reduce)');

// Keep the city and its lights in the same place on every visit.
let seed = 88;
function random() {
  seed = seed * 16807 % 2147483647;
  return seed / 2147483647;
}
function draw(parent, tag, attrs) {
  const node = document.createElementNS(sky.namespaceURI, tag);
  for (const [key, value] of Object.entries(attrs)) node.setAttribute(key, value);
  parent.append(node);
}
const stars = sky.querySelector('#stars');
for (let i = 0; i < 155; i++) {
  draw(stars, 'circle', {
    cx: random()*620, cy: random()*274, r: .45+1.35*random(),
    fill: 'white', opacity: random()*.8+.2
  });
}
const city = sky.querySelector('#city');
for (let layer = 0; layer < 2; layer++) {
  for (let x = 0; x < 620;) {
    const width = 10 + Math.floor(random()*30);
    const y = 316 - random()*45 - (1-layer)*28 - 65*Math.sin(x*.008+layer)**6*random();
    draw(city, 'rect', { x, y, width: width+1, height: 180, fill: layer ? '#0b1230' : '#434368' });
    for (let u=x+4; u<x+width-3; u+=7) {
      for (let v=y+6; v<338; v+=9) {
        if (random()<.17) draw(city, 'rect', {
          x:u, y:v, width:3, height:4, fill:'#ffdf98', opacity:.45+random()/2
        });
      }
    }
    x += width;
  }
}
const rain = sky.querySelector('#rain');
for (let i=0; i<105; i++) {
  const x = random()*680;
  const y = random()*170;
  for (const offset of [-170, 0, 170]) {
    draw(rain, 'path', { d: 'M'+(x-offset*.2)+' '+(y+offset)+' l-2 10' });
  }
}

const scenes = ['night', 'day', 'wet'];
let index = 0;
let timer;
let playing = !reduced.matches;
function advance() {
  index = (index+1) % scenes.length;
  sky.dataset.scene = scenes[index];
}
function schedule() {
  clearInterval(timer);
  const running = playing && !document.hidden;
  sky.classList.toggle('running', running);
  toggle.classList.toggle('paused', !playing);
  toggle.title = playing ? 'Pause sky' : 'Play sky';
  toggle.setAttribute('aria-label', toggle.title);
  toggle.hidden = reduced.matches;
  if (running) timer = setInterval(advance, 12000);
}
toggle.onclick = () => {
  playing = !playing;
  schedule();
};
document.querySelector('#next').onclick = () => {
  advance();
  schedule();
};
reduced.onchange = () => {
  playing = !reduced.matches;
  schedule();
};
document.addEventListener('visibilitychange', schedule);
schedule();
document.querySelector('figcaption').hidden = false;
