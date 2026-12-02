import './styles.css';

const TOPIC = 'skysword-steven-muv7gtdejszt';
const NTFY = 'https://ntfy.sh';

const SITES = [
    { id: '1', name: 'Site N°1 • 1H30', host: 'serveur-prive.net' },
    { id: '4', name: 'Site N°2 • 3H', host: 'serveur-minecraft.com' },
];

type Msg = { time: number; tags?: string[]; event: string };

// Pour chaque site : heure (s) de la prochaine alerte programmée, ou 0 si le vote est dispo.
const next: Record<string, number> = {};
let loaded = false;
let failed = false;
let botRun = 0; // dernier passage réussi du robot (ms)
const RUNS = 'https://api.github.com/repos/scottpaul62/scottpaul62/actions/workflows/vote-bot.yml/runs?status=success&per_page=1';

const $ = (sel: string) => document.querySelector(sel) as HTMLElement;

function hms(sec: number): string {
    const p = (n: number) => String(n).padStart(2, '0');
    return `${p(Math.floor(sec / 3600))}:${p(Math.floor(sec / 60) % 60)}:${p(sec % 60)}`;
}

function hm(sec: number): string {
    return new Date(sec * 1000).toLocaleTimeString('fr-FR', { hour: '2-digit', minute: '2-digit' });
}

async function refresh(): Promise<void> {
    try {
        const r = await fetch(`${NTFY}/${TOPIC}/json?poll=1&sched=1&since=24h`, { cache: 'no-store' });
        if (!r.ok) throw new Error(String(r.status));
        const msgs = (await r.text())
            .split('\n')
            .filter(Boolean)
            .map((l) => JSON.parse(l) as Msg)
            .filter((m) => m.event === 'message');
        const now = Date.now() / 1000;
        for (const s of SITES) {
            const future = msgs
                .filter((m) => (m.tags || []).includes('site' + s.id) && m.time > now)
                .map((m) => m.time);
            next[s.id] = future.length ? Math.min(...future) : 0;
        }
        loaded = true;
        failed = false;
    } catch {
        failed = true;
    }
    render();
}

function render(): void {
    const now = Math.floor(Date.now() / 1000);
    $('#sites').innerHTML = SITES.map((s) => {
        let status = '…';
        let cls = '';
        let info = s.host;
        if (loaded) {
            const t = next[s.id];
            if (t > now) {
                status = hms(t - now);
                info = `Alerte à ${hm(t)} • ${s.host}`;
            } else {
                status = '✅ Vote dispo';
                cls = 'ready';
            }
        }
        return `<article class="card site"><h2>${s.name}</h2>
            <div class="count ${cls}">${status}</div><p class="host">${info}</p></article>`;
    }).join('');
    $('#note').textContent = failed
        ? '⚠ Impossible de lire l’état pour le moment. Les alertes, elles, continuent.'
        : !loaded
            ? 'Chargement…'
            : (botRun ? `Dernière vérification sur skysword.fr : ${ago(botRun)}. ` : '')
                + 'Tu viens de voter ? Le robot le verra à son prochain passage (toutes les 5 à 10 min).';
}

async function refreshBot(): Promise<void> {
    try {
        const r = await fetch(RUNS, { cache: 'no-store' });
        if (!r.ok) return;
        const run = (await r.json()).workflow_runs?.[0];
        if (run) botRun = Date.parse(run.updated_at);
    } catch {
        /* info facultative */
    }
}

function ago(ms: number): string {
    const min = Math.floor((Date.now() - ms) / 60000);
    if (min < 1) return 'à l’instant';
    if (min < 60) return `il y a ${min} min`;
    return `à ${new Date(ms).toLocaleTimeString('fr-FR', { hour: '2-digit', minute: '2-digit' })}`;
}

$('#topic').textContent = TOPIC;
($('#sublink') as HTMLAnchorElement).href = `ntfy://ntfy.sh/${TOPIC}`;
($('#weblink') as HTMLAnchorElement).href = `${NTFY}/${TOPIC}`;
$('#copy').addEventListener('click', () => {
    const t = $('#toast');
    navigator.clipboard?.writeText(TOPIC).then(
        () => (t.textContent = 'Nom du canal copié'),
        () => (t.textContent = TOPIC),
    );
    t.classList.add('on');
    window.setTimeout(() => t.classList.remove('on'), 2500);
});

void refresh();
void refreshBot().then(render);
window.setInterval(() => void refresh(), 60_000);
window.setInterval(() => void refreshBot(), 120_000);
window.setInterval(render, 1000);
