document.querySelector("#art").outerHTML = `<svg id="sky" viewBox="19 18 70 68" role="img" aria-label="An illustrated city under a changing sky inside an umbrella">
          <defs>
            <path id="fabric" d="M23 55C23 37 37 24 54 24C71 24 85 37 85 55Q77 50.5 69.5 55Q62 50.5 54 55Q46 50.5 38.5 55Q31 50.5 23 55Z"/>
            <clipPath id="rim"><use href="#fabric"/></clipPath>
            <linearGradient id="dusk" x2="0" y2="1">
              <stop stop-color="#0b1230"/><stop offset=".56" stop-color="#263e78"/>
              <stop offset=".82" stop-color="#957da5"/><stop offset="1" stop-color="#ffbd91"/>
            </linearGradient>
            <linearGradient id="day" x2="0" y2="1">
              <stop stop-color="#428bd5"/><stop offset="1" stop-color="#ffedbc"/>
            </linearGradient>
            <linearGradient id="wet" x2="0" y2="1">
              <stop stop-color="#202a53"/><stop offset="1" stop-color="#9cb6cc"/>
            </linearGradient>
            <path id="cloud" d="M0 0a32 32 0 0 1 39-32a52 52 0 0 1 100 9a29 29 0 0 1 35 23Z"/>
          </defs>
          <path stroke="#ff5a36" stroke-width="4" stroke-linecap="round" fill="none" d="M54 24V76C54 83 46 83 46 76"/>
          <g clip-path="url(#rim)">
            <g transform="translate(23 24) scale(.1)">
              <rect width="620" height="338" fill="url(#dusk)"/>
              <g id="stars"></g>
              <path transform="translate(369 140) scale(.8)" fill="#ffefa9" d="M0 -44A45 45 0 1 0 41 21A49 49 0 0 1 0 -44"/>
              <g class="day">
                <rect width="620" height="338" fill="url(#day)"/>
                <circle cx="252" cy="110" r="32" fill="#fff4a8"/>
                <g class="drift" fill="#fffaf0">
                  <use href="#cloud" x="102" y="206"/>
                  <use href="#cloud" transform="translate(365 166) scale(.8)"/>
                </g>
              </g>
              <g class="wet">
                <rect width="620" height="338" fill="url(#wet)"/>
                <g class="drift" fill="#adc0d4" opacity=".52">
                  <use href="#cloud" transform="translate(60 157) scale(1.3)"/>
                  <use href="#cloud" x="304" y="119"/>
                  <use href="#cloud" x="434" y="182"/>
                </g>
                <g id="rain" stroke="#d7ecff" stroke-width="2"></g>
              </g>
              <g id="city"></g>
            </g>
          </g>
          <g fill="none" stroke="#101b42" stroke-width=".45">
            <use href="#fabric"/>
            <path d="M38.5 55Q42 33 54 24V55M54 24Q66 33 69.5 55"/>
          </g>
        </svg>`;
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
