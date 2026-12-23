// Plays back what the real engine answered for each key. It does not convert anything itself.
{
const said = [
 ["ma", ["m|ম|ম|মনে|মধ্যে","ma|মা|মা|মানুষ|মারা"]],
 ["kemon", ["k|ক|ক|করে|করা","ke|কে|কে|কি|কী","kem|কেম|কিম|কেমন|কাম","kemo|কেম|কিম|কাম|কেম","kemon|কেমন|কেমন|কেমনে|কামনা"]],
 ["acho", ["a|আ|এ|আমি|আমার","ac|আচ|আছ|আছে|এক","ach|আছ|আছ|আছে|আছেন","acho|আছ|আছো|আছ|আঁচ"]]];
const q = s => document.querySelector(s), done = q('#done'), now = q('#now'), latin = q('#latin'), sent = q('#sent'), answer = q('#answer'),
  strip = document.querySelectorAll('.strip span'), button = q('.hold'), keys = {}, none = ['', '', ''];
document.querySelectorAll('.row b[data-k]').forEach(b => keys[b.dataset.k] = b);
const steps = [{text: '', typed: '', now: '', offers: none, wait: 1100}];
let text = '', typed = '';
for (const [word, states] of said) {
  for (const s of states) {
    const [k, exact, ...offers] = s.split('|');
    steps.push({key: k.at(-1), text, typed: typed + k, now: exact, offers, wait: k === word ? 950 : 300});
  }
  text += states.at(-1).split('|')[2] + ' '; typed += word + ' ';
  steps.push({key: ' ', text, typed, now: '', offers: none, wait: 420});
}
steps.at(-1).wait = 1000;
steps.push({key: 'send', text: '', typed: '', now: '', offers: none, sent: 1, wait: 1500});
steps.push({text: '', typed: '', now: '', offers: none, sent: 1, answer: 1, wait: 4200});
let at = 0, timer = 0, lit;
const show = s => {
  done.textContent = s.text; now.textContent = s.now; latin.textContent = s.typed;
  strip.forEach((e, i) => e.textContent = s.offers[i]);
  sent.classList.toggle('off', !s.sent); answer.classList.toggle('off', !s.answer);
  lit?.classList.remove('on'); lit = keys[s.key]; lit?.classList.add('on');
  setTimeout(l => l?.classList.remove('on'), 180, lit);
};
const go = () => { show(steps[at]); const w = steps[at].wait; at = (at + 1) % steps.length; timer = setTimeout(go, w); };
const label = () => button.textContent = timer ? button.dataset.stop : button.dataset.play;
button.hidden = false;
button.onclick = () => { if (timer) { clearTimeout(timer); timer = 0; } else go(); label(); };
if (!matchMedia('(prefers-reduced-motion: reduce)').matches) go();
label();
}
