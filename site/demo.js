// Plays back what the real engine answered for each key. It does not convert anything itself.
{
const said = [
 [["amra",["a|আ|এ|আমি|আমার","am|আম|আম|আমি|আমার","amr|আম্র|আমর|আমরা|অমর","amra|আম্রা|আমরা|আমর|অমর"]],
  ["bangla",["b|ব|অব|বলে|বা","ba|বা|বা|বাবা|বাড়ি","ban|বান|বন|বাঁ|বন্ধ","bang|বাং|ব্যাঙ|বাংলা|বাংলাদেশ","bangl|বাংল|বেঙ্গল|বাংলা|বাংলাদেশ","bangla|বাংলা|বাংলা|বাংলাদেশ|বাংলাদেশের"]],
  ["likhi",["l|ল|ল|লাভ|লোক","li|লি|লি|লিখে|লিখেছেন","lik|লিক|লিক|লেক|অলীক","likh|লিখ|লাখ|লিখে|লিখেছেন","likhi|লিখি|লিখি|লিখে|লিখিত"]]],
 [["ajke",["a|আ|এ|আমি|আমার","aj|আজ|আজ|আজও|আজকে","ajk|আজক|আজক|আজকে|আজকের","ajke|আজকে|আজকে|আজকের|আজকেই"]],
  ["brishti",["b|ব|অব|বলে|বা","br|ব্র|বড়|বর|ব্রিটিশ","bri|ব্রি|ব্রি|ব্রিটিশ|বৃদ্ধি","bris|ব্রিস|বরিস|ব্রিস|বৃষ্টি","brish|ব্রিশ|বরিস|বৃষ্টি|বরিশাল","brisht|ব্রিশ্ত|ব্রেস্ট|বৃষ্টি|বৃষ্টির","brishti|ব্রিশ্তি|বৃষ্টি|বৃষ্টির|বৃষ্টিতে"]],
  ["hobe",["h|হ|হ|হয়|হবে","ho|হ|হয়|হয়ে|হও","hob|হব|হব|হবে|হবার","hobe|হবে|হবে|হব|হবেন"]]]];
const q = s => document.querySelector(s), done = q('#done'), now = q('#now'), latin = q('#latin'),
  strip = document.querySelectorAll('.strip span'), button = q('.hold'), keys = {};
document.querySelectorAll('.row b[data-k]').forEach(b => keys[b.dataset.k] = b);
// Every step of both sentences, one after the other.
const steps = [];
for (const line of said) {
  let text = '', typed = '';
  steps.push({text, typed, now: '', offers: ['', '', ''], wait: 700});
  for (const [word, states] of line) {
    for (const s of states) {
      const [k, exact, ...offers] = s.split('|');
      steps.push({key: k.at(-1), text, typed: typed + k, now: exact, offers, wait: k === word ? 850 : 260});
    }
    text += states.at(-1).split('|')[2] + ' '; typed += word + ' ';
    steps.push({key: ' ', text, typed, now: '', offers: ['', '', ''], wait: 380});
  }
  steps.at(-1).wait = 2600;
}
let at = 0, timer = 0, lit;
const show = s => {
  done.textContent = s.text; now.textContent = s.now; latin.textContent = s.typed;
  strip.forEach((e, i) => e.textContent = s.offers[i] || '');
  lit?.classList.remove('on'); lit = keys[s.key]; lit?.classList.add('on');
  setTimeout(l => l?.classList.remove('on'), 170, lit);
};
const go = () => { show(steps[at]); const w = steps[at].wait; at = (at + 1) % steps.length; timer = setTimeout(go, w); };
const label = () => button.textContent = timer ? button.dataset.stop : button.dataset.play;
button.hidden = false;
button.onclick = () => { if (timer) { clearTimeout(timer); timer = 0; } else go(); label(); };
if (!matchMedia('(prefers-reduced-motion: reduce)').matches) go();
label();
}
