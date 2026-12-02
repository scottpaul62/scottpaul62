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
let lastCheck = 0;
let failed = false;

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
        lastCheck = Date.now();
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
    const ago = lastCheck ? Math.round((Date.now() - lastCheck) / 1000) : 0;
    $('#note').textContent = failed
        ? '⚠ Impossible de lire l’état pour le moment. Les alertes, elles, continuent.'
        : loaded
            ? `Minuteurs lus sur skysword.fr par le robot (toutes les ~5 min). Vérifié il y a ${ago} s.`
            : 'Chargement…';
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
window.setInterval(() => void refresh(), 60_000);
window.setInterval(render, 1000);
