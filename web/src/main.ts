import './styles.css';

type Site = {
    name: string;
    url: string;
    cd: number; // délai entre deux votes, en minutes
    next: number; // epoch ms où le vote redevient possible (0 = prêt)
    last: number; // dernier vote
    alert: number; // heure de l'alerte programmée chez ntfy
    err: boolean; // la dernière programmation a échoué
};

type State = {
    pseudo: string;
    topic: string;
    margin: number; // secondes ajoutées au délai
    tested: boolean;
    sites: Site[];
};

const KEY = 'votes-skysword-v1';
const NTFY = 'https://ntfy.sh';

function randomTopic(): string {
    const chars = 'abcdefghijkmnpqrstuvwxyz23456789';
    let s = '';
    const buf = new Uint32Array(14);
    crypto.getRandomValues(buf);
    buf.forEach((n) => (s += chars[n % chars.length]));
    return 'vote-steven-' + s;
}

function defaults(): State {
    return {
        pseudo: 'StevenO2LP',
        topic: randomTopic(),
        margin: 60,
        tested: false,
        sites: [
            { name: 'Site N°1', url: 'https://serveur-minecraft.com/', cd: 90, next: 0, last: 0, alert: 0, err: false },
            { name: 'Site N°2', url: 'https://serveur-prive.net/', cd: 180, next: 0, last: 0, alert: 0, err: false },
        ],
    };
}

function load(): State {
    try {
        const raw = localStorage.getItem(KEY);
        if (raw) return { ...defaults(), ...JSON.parse(raw) } as State;
    } catch {
        /* stockage indisponible : on repart des valeurs par défaut */
    }
    return defaults();
}

const state = load();

function save(): void {
    try {
        localStorage.setItem(KEY, JSON.stringify(state));
    } catch {
        /* ignoré */
    }
}
save();

const $ = <T extends HTMLElement>(sel: string, root: ParentNode = document): T => root.querySelector(sel) as T;

function toast(msg: string): void {
    const t = $('#toast');
    t.textContent = msg;
    t.classList.add('on');
    window.setTimeout(() => t.classList.remove('on'), 2800);
}

function hms(ms: number): string {
    const s = Math.ceil(ms / 1000);
    const p = (n: number) => String(n).padStart(2, '0');
    return `${p(Math.floor(s / 3600))}:${p(Math.floor(s / 60) % 60)}:${p(s % 60)}`;
}

function hm(t: number): string {
    return new Date(t).toLocaleTimeString('fr-FR', { hour: '2-digit', minute: '2-digit' });
}

function cdLabel(min: number): string {
    const h = Math.floor(min / 60);
    const m = min % 60;
    if (!h) return `${m}MIN`;
    return m ? `${h}H${String(m).padStart(2, '0')}` : `${h}H`;
}

/** "01:06:47" → ms ; "38:38" → 38 min 38 s ; "45" → 45 min ; "1h30" → 1 h 30. -1 si invalide. */
function parseDuration(input: string): number {
    let s = input.trim();
    if (!s) return -1;
    const hours = /h/i.test(s);
    s = s.replace(/h/gi, ':').replace(/[m\s]/gi, ':');
    if (s.endsWith(':')) s += '0';
    let p = s.split(/[:.]+/).map((x) => Number(x));
    if (p.some((n) => !Number.isFinite(n) || n < 0)) return -1;
    if (hours && p.length === 2) p = [p[0], p[1], 0];
    let h = 0, m = 0, sec = 0;
    if (p.length === 3) [h, m, sec] = p;
    else if (p.length === 2) [m, sec] = p;
    else if (p.length === 1) [m] = p;
    else return -1;
    return ((h * 60 + m) * 60 + sec) * 1000;
}

function pageUrl(): string {
    return location.origin + location.pathname;
}

async function publish(body: Record<string, unknown>): Promise<boolean> {
    try {
        const r = await fetch(NTFY + '/', {
            method: 'POST',
            body: JSON.stringify({ topic: state.topic, ...body }),
            keepalive: true,
        });
        return r.ok;
    } catch {
        return false;
    }
}

/** Programme chez ntfy la notification « va voter » pour l'heure où le site redevient dispo. */
async function scheduleAlert(i: number): Promise<void> {
    const site = state.sites[i];
    const at = site.next;
    if (at <= Date.now()) return;
    const ok = await publish({
        title: `🗳️ Va voter ! ${site.name}`,
        message: `Ton vote est dispo (${state.pseudo}). Touche ici pour voter.`,
        priority: 5,
        tags: ['ballot_box_with_ballot'],
        click: `${pageUrl()}#v${i}`,
        delay: String(Math.floor(at / 1000)),
    });
    site.alert = ok ? at : 0;
    site.err = !ok;
    save();
    render();
    toast(ok ? `Alerte programmée à ${hm(at)}` : 'Échec : alerte non programmée (réseau ?)');
}

function startCooldown(i: number): Promise<void> {
    const site = state.sites[i];
    const now = Date.now();
    site.last = now;
    site.next = now + site.cd * 60_000 + state.margin * 1000;
    save();
    return scheduleAlert(i);
}

function copyPseudo(): void {
    navigator.clipboard?.writeText(state.pseudo).catch(() => undefined);
}

function siteCard(site: Site, i: number): string {
    return `
    <article class="card site" data-i="${i}">
        <h2 class="name"></h2>
        <p class="host"></p>
        <div class="count"></div>
        <div class="info"></div>
        <a class="vote" target="_blank" rel="noopener">VOTER</a>
        <div class="row">
            <button class="btn" data-act="sync">⏱ Synchro</button>
            <button class="btn" data-act="reset">↺ Raté</button>
            <button class="btn" data-act="edit">✎ Lien</button>
        </div>
        <div class="panel" data-panel="sync" hidden>
            <label for="sync${i}">Minuteur affiché sur la page de vote du serveur</label>
            <input id="sync${i}" inputmode="numeric" placeholder="01:06:47">
            <button class="btn" data-act="sync-ok">Valider</button>
        </div>
        <div class="panel" data-panel="edit" hidden>
            <label for="url${i}">Lien de la page de vote (Chrome : historique → appui long → Copier le lien)</label>
            <input id="url${i}" type="url" value="">
            <label for="cd${i}">Délai entre deux votes (minutes)</label>
            <input id="cd${i}" type="number" min="1" value="${site.cd}">
            <button class="btn" data-act="edit-ok">Enregistrer</button>
        </div>
    </article>`;
}

function renderSetup(): void {
    const box = $('#setup');
    box.className = 'card setup';
    const sub = `ntfy://ntfy.sh/${state.topic}`;
    box.innerHTML = `
        <h2>${state.tested ? '✅ Alertes activées' : '🔔 Activer les alertes (une seule fois)'}</h2>
        <ol>
            <li>Installe l'appli gratuite <a class="link" target="_blank" rel="noopener"
                href="https://play.google.com/store/apps/details?id=io.heckel.ntfy">ntfy</a> depuis le Play Store.</li>
            <li>Abonne-toi à ton canal privé : <a class="link" id="sublink">ouvrir dans ntfy</a>,
                ou dans ntfy touche « + » et colle ce nom :
                <div class="topic"><code id="topic"></code><button class="btn" data-act="copy-topic">Copier</button></div>
                <small>Play Store bloqué aussi ? <a class="link" id="weblink" target="_blank" rel="noopener">Ouvre ton canal
                dans Chrome</a>, touche « S'abonner » puis autorise les notifications.</small>
            </li>
            <li><button class="btn" data-act="test">Envoyer une notif de test</button>
                <span id="testres"></span></li>
        </ol>`;
    $('#topic', box).textContent = state.topic;
    const main = box.parentElement!;
    if (!state.tested) main.insertBefore(box, $('#sites'));
    else main.insertBefore(box, $('.help'));
    ($('#sublink', box) as HTMLAnchorElement).href = sub;
    ($('#weblink', box) as HTMLAnchorElement).href = `${NTFY}/${state.topic}`;
}

function render(): void {
    $('#pseudo').textContent = state.pseudo;
    const wrap = $('#sites');
    if (!wrap.children.length) {
        wrap.innerHTML = state.sites.map(siteCard).join('');
        state.sites.forEach((s, i) => {
            ($(`#url${i}`) as HTMLInputElement).value = s.url;
        });
    }
    const now = Date.now();
    state.sites.forEach((s, i) => {
        const card = $(`.site[data-i="${i}"]`);
        $('.name', card).textContent = `${s.name} • ${cdLabel(s.cd)}`;
        let host = s.url;
        try {
            host = new URL(s.url).host;
        } catch {
            /* lien brut */
        }
        $('.host', card).textContent = host;
        const left = s.next - now;
        const count = $('.count', card);
        const vote = $('.vote', card) as HTMLAnchorElement;
        vote.href = s.url;
        if (left <= 0) {
            count.textContent = '✅ PRÊT À VOTER';
            count.className = 'count ready';
            vote.className = 'vote';
        } else {
            count.textContent = hms(left);
            count.className = 'count';
            vote.className = 'vote wait';
        }
        const info = $('.info', card);
        const parts: string[] = [];
        if (s.err && left > 0) parts.push('⚠ Alerte non programmée — touche Synchro pour réessayer');
        else if (s.alert > now) parts.push(`🔔 Alerte à ${hm(s.alert)}`);
        if (s.last) parts.push(`Dernier vote ${hm(s.last)}`);
        info.textContent = parts.join('  •  ');
        info.className = s.err && left > 0 ? 'info err' : 'info';
    });
}

document.addEventListener('click', (e) => {
    const el = (e.target as HTMLElement).closest('[data-act], .vote') as HTMLElement | null;
    if (!el) return;
    const card = el.closest('.site') as HTMLElement | null;
    const i = card ? Number(card.dataset.i) : -1;
    const act = el.dataset.act;

    if (el.classList.contains('vote') && i >= 0) {
        copyPseudo();
        void startCooldown(i);
        return; // le lien ouvre le site dans un nouvel onglet
    }
    if (act === 'sync' || act === 'edit') {
        const panel = $(`[data-panel="${act}"]`, card!);
        panel.hidden = !panel.hidden;
        if (!panel.hidden) ($('input', panel) as HTMLInputElement).focus();
    } else if (act === 'sync-ok' && i >= 0) {
        const input = $(`#sync${i}`) as HTMLInputElement;
        const ms = parseDuration(input.value);
        if (ms < 0) {
            toast('Format invalide. Exemple : 01:06:47');
            return;
        }
        const s = state.sites[i];
        s.next = ms > 0 ? Date.now() + ms + state.margin * 1000 : 0;
        s.alert = 0;
        s.err = false;
        save();
        input.value = '';
        $('[data-panel="sync"]', card!).hidden = true;
        if (s.next) void scheduleAlert(i);
        else toast('Site prêt à voter');
        render();
    } else if (act === 'edit-ok' && i >= 0) {
        const s = state.sites[i];
        let url = ($(`#url${i}`) as HTMLInputElement).value.trim();
        if (url && !/^https?:\/\//i.test(url)) url = 'https://' + url;
        if (url) s.url = url;
        const cd = Number(($(`#cd${i}`) as HTMLInputElement).value);
        if (Number.isFinite(cd) && cd >= 1) s.cd = Math.round(cd);
        save();
        $('[data-panel="edit"]', card!).hidden = true;
        toast('Enregistré');
        render();
    } else if (act === 'reset' && i >= 0) {
        const s = state.sites[i];
        s.next = 0;
        s.alert = 0;
        s.err = false;
        save();
        toast('Remis à « prêt »');
        render();
    } else if (act === 'copy-topic') {
        navigator.clipboard?.writeText(state.topic).then(() => toast('Nom du canal copié'), () => toast(state.topic));
    } else if (act === 'test') {
        const res = $('#testres');
        res.textContent = ' Envoi…';
        void publish({
            title: '✅ Test Votes SkySword',
            message: 'Les alertes de vote marchent !',
            priority: 5,
            click: pageUrl(),
        }).then((ok) => {
            if (ok) {
                state.tested = true;
                save();
                renderSetup();
                $('#testres').innerHTML = ' <span class="ok">Envoyée ! Tu dois la recevoir sur ton téléphone.</span>';
            } else {
                res.textContent = ' Échec de l’envoi, réessaie dans un instant.';
            }
        });
    }
});

/** Arrivée depuis une notification (#v0 / #v1) : on lance le minuteur et on file sur le site. */
function handleHash(): void {
    const m = /^#v(\d)$/.exec(location.hash);
    if (!m) return;
    const i = Number(m[1]);
    history.replaceState(null, '', pageUrl());
    if (!state.sites[i]) return;
    copyPseudo();
    const url = state.sites[i].url;
    const timeout = new Promise<void>((r) => window.setTimeout(r, 4000));
    void Promise.race([startCooldown(i), timeout]).then(() => location.assign(url));
}

renderSetup();
render();
handleHash();
window.addEventListener('hashchange', handleHash);
window.setInterval(render, 1000);
