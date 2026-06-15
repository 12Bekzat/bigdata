import {
  Activity,
  AlertTriangle,
  ArrowRight,
  ArrowUpRight,
  BarChart3,
  Bell,
  BrainCircuit,
  Check,
  CheckCircle2,
  Clock,
  DatabaseZap,
  FileText,
  Gauge,
  Globe2,
  Layers3,
  LineChart,
  Lock,
  LogOut,
  MapPin,
  Newspaper,
  Radar,
  RefreshCw,
  Save,
  Search,
  ServerCog,
  Settings,
  ShieldCheck,
  SlidersHorizontal,
  Sparkles,
  TrendingUp,
  Trash2,
  User,
  Users,
} from 'lucide-react';
import { useEffect, useMemo, useState } from 'react';

const API_ROOT = import.meta.env.VITE_API_ROOT || 'http://localhost:8081/api';
const TRENDS_API = `${API_ROOT}/trends`;
const AUTH_API = `${API_ROOT}/auth`;
const ADMIN_API = `${API_ROOT}/admin`;

const filtersConfig = {
  region: ['Global', 'Kazakhstan', 'Almaty', 'Astana', 'United States', 'Europe', 'East Asia', 'Middle East'],
  category: ['all', 'ai', 'economy', 'climate', 'health', 'politics', 'cybersecurity', 'education', 'culture'],
  window: ['1h', '24h', '7d', '30d'],
  platform: ['all', 'news', 'social', 'video', 'forums'],
};

const emptyData = {
  generatedAt: new Date().toISOString(),
  liveStatus: 'not-loaded',
  filters: { region: 'Global', category: 'all', window: '24h', platform: 'all' },
  kpis: [
    { label: 'Indexed volume', value: '0', delta: 'waiting for live data', tone: 'good' },
    { label: 'Active regions', value: '0', delta: 'from article origins', tone: 'good' },
    { label: 'Avg sentiment', value: '0', delta: 'no samples', tone: 'good' },
    { label: 'Emerging topics', value: '0', delta: 'no live records', tone: 'hot' },
  ],
  trends: [],
  regions: [],
  sources: [],
  modelSignals: [],
  liveArticles: [],
};

const navItems = [
  { id: 'dashboard', label: 'Dashboard', icon: BarChart3 },
  { id: 'explore', label: 'Explore', icon: Radar },
  { id: 'alerts', label: 'Alerts', icon: Bell },
  { id: 'regions', label: 'Regions', icon: Globe2 },
  { id: 'forecast', label: 'Forecast Lab', icon: LineChart },
  { id: 'sources', label: 'Sources', icon: ServerCog },
  { id: 'reports', label: 'Reports', icon: FileText },
  { id: 'admin', label: 'Admin', icon: Settings, admin: true },
  { id: 'account', label: 'Account', icon: User },
];

async function request(url, options = {}) {
  const token = localStorage.getItem('trendscope_token');
  const headers = {
    'Content-Type': 'application/json',
    ...(options.headers || {}),
    ...(token ? { Authorization: `Bearer ${token}` } : {}),
  };
  const response = await fetch(url, { ...options, headers });
  if (!response.ok) {
    let message = `API ${response.status}`;
    try {
      const payload = await response.json();
      message = payload.detail || payload.message || message;
    } catch {
      message = response.statusText || message;
    }
    throw new Error(message);
  }
  if (response.status === 204) {
    return null;
  }
  if (!response.headers.get('content-type')?.includes('application/json')) {
    return null;
  }
  return response.json();
}

function App() {
  const [user, setUser] = useState(null);
  const [authReady, setAuthReady] = useState(false);
  const [page, setPage] = useState('dashboard');
  const [filters, setFilters] = useState({
    region: 'Global',
    category: 'all',
    window: '24h',
    platform: 'all',
  });
  const [query, setQuery] = useState('');
  const [data, setData] = useState(emptyData);
  const [loading, setLoading] = useState(false);
  const [error, setError] = useState('');

  useEffect(() => {
    const token = localStorage.getItem('trendscope_token');
    if (!token) {
      setAuthReady(true);
      return;
    }
    request(`${AUTH_API}/me`)
      .then(setUser)
      .catch(() => localStorage.removeItem('trendscope_token'))
      .finally(() => setAuthReady(true));
  }, []);

  useEffect(() => {
    if (!user) return;
    fetchDashboard(filters, setLoading, setData, setError);
  }, [filters, user]);

  const visibleTrends = useMemo(() => {
    const value = query.trim().toLowerCase();
    if (!value) return data.trends || [];
    return (data.trends || []).filter((trend) =>
      `${trend.title} ${trend.category} ${trend.region} ${trend.hashtags?.join(' ')}`.toLowerCase().includes(value),
    );
  }, [data.trends, query]);

  if (!authReady) {
    return <LoadingScreen />;
  }

  if (!user) {
    return <AuthPage onAuth={setUser} />;
  }

  function logout() {
    request(`${AUTH_API}/logout`, { method: 'POST' }).catch(() => null);
    localStorage.removeItem('trendscope_token');
    setUser(null);
    setPage('dashboard');
  }

  return (
    <main className="workspace-shell">
      <aside className="side-nav">
        <div className="brand-mark">
          <Radar size={22} />
          <div>
            <strong>TrendScope</strong>
            <span>Media intelligence</span>
          </div>
        </div>
        <nav>
          {navItems.filter((item) => !item.admin || user.role === 'ADMIN').map((item) => (
            <button key={item.id} className={page === item.id ? 'active' : ''} onClick={() => setPage(item.id)}>
              <item.icon size={18} />
              {item.label}
            </button>
          ))}
        </nav>
        <div className="side-user">
          <div className="avatar">{initials(user.name)}</div>
          <div>
            <strong>{user.name}</strong>
            <span>{user.role}</span>
          </div>
          <button className="plain-icon" onClick={logout} title="Sign out">
            <LogOut size={17} />
          </button>
        </div>
      </aside>

      <section className="content-shell">
        <TopBar page={page} user={user} />
        {error && <div className="alert"><AlertTriangle size={18} /> {error}</div>}

        {page === 'dashboard' && (
          <DashboardPage
            data={data}
            filters={filters}
            setFilters={setFilters}
            query={query}
            setQuery={setQuery}
            visibleTrends={visibleTrends}
            loading={loading}
            refresh={() => fetchDashboard(filters, setLoading, setData, setError)}
          />
        )}
        {page === 'explore' && <ExplorePage data={data} visibleTrends={visibleTrends} query={query} setQuery={setQuery} />}
        {page === 'alerts' && <AlertsPage filters={filters} />}
        {page === 'regions' && <RegionsPage data={data} filters={filters} setFilters={setFilters} />}
        {page === 'forecast' && <ForecastLabPage filters={filters} setFilters={setFilters} data={data} />}
        {page === 'sources' && <SourcesPage filters={filters} />}
        {page === 'reports' && <ReportsPage data={data} filters={filters} />}
        {page === 'admin' && user.role === 'ADMIN' && <AdminPage currentUser={user} onSelfDeleted={logout} />}
        {page === 'account' && <AccountPage user={user} onUserChange={setUser} />}
      </section>
    </main>
  );
}

function fetchDashboard(filters, setLoading, setData, setError) {
  const params = new URLSearchParams(filters).toString();
  setLoading(true);
  request(`${TRENDS_API}/dashboard?${params}`)
    .then((payload) => {
      setData(payload);
      setError('');
    })
    .catch((error) => {
      setData({ ...emptyData, generatedAt: new Date().toISOString(), liveStatus: 'backend-unavailable' });
      setError(`Backend unavailable: ${error.message}`);
    })
    .finally(() => setLoading(false));
}

function AuthPage({ onAuth }) {
  const [mode, setMode] = useState('login');
  const [form, setForm] = useState({ name: '', email: '', password: '' });
  const [error, setError] = useState('');
  const [loading, setLoading] = useState(false);

  function submit(event) {
    event.preventDefault();
    setLoading(true);
    setError('');
    request(`${AUTH_API}/${mode === 'login' ? 'login' : 'register'}`, {
      method: 'POST',
      body: JSON.stringify(form),
    })
      .then((payload) => {
        localStorage.setItem('trendscope_token', payload.token);
        onAuth(payload.user);
      })
      .catch((err) => setError(err.message))
      .finally(() => setLoading(false));
  }

  return (
    <main className="auth-shell">
      <section className="auth-hero">
        <div className="eyebrow"><Radar size={16} /> Big Data trend detection</div>
        <h1>TrendScope Analytics</h1>
        <p>Secure workspace for media monitoring, regional intelligence, reports and admin governance.</p>
      </section>
      <form className="auth-card" onSubmit={submit}>
        <div>
          <span className="section-kicker">{mode === 'login' ? 'Welcome back' : 'Create workspace account'}</span>
          <h2>{mode === 'login' ? 'Sign in' : 'Register'}</h2>
        </div>
        {mode === 'register' && (
          <label>
            Name
            <input value={form.name} onChange={(event) => setForm({ ...form, name: event.target.value })} />
          </label>
        )}
        <label>
          Email
          <input type="email" value={form.email} onChange={(event) => setForm({ ...form, email: event.target.value })} />
        </label>
        <label>
          Password
          <input type="password" value={form.password} onChange={(event) => setForm({ ...form, password: event.target.value })} />
        </label>
        {error && <div className="alert compact"><AlertTriangle size={16} /> {error}</div>}
        <button className="primary-button" disabled={loading}>
          {loading ? 'Please wait' : mode === 'login' ? 'Sign in' : 'Create account'}
          <ArrowRight size={17} />
        </button>
        <button className="link-button" type="button" onClick={() => setMode(mode === 'login' ? 'register' : 'login')}>
          {mode === 'login' ? 'Need an account? Register' : 'Already registered? Sign in'}
        </button>
        <p className="auth-note">The first registered user receives ADMIN role automatically.</p>
      </form>
    </main>
  );
}

function TopBar({ page, user }) {
  return (
    <header className="top-bar">
      <div>
        <span className="section-kicker">{page}</span>
        <h1>{titleForPage(page)}</h1>
      </div>
      <div className="top-actions">
        <span className="status-pill role"><span /> {user.role}</span>
      </div>
    </header>
  );
}

function DashboardPage({ data, filters, setFilters, query, setQuery, visibleTrends, loading, refresh }) {
  const featured = visibleTrends[0] || null;
  return (
    <>
      <section className="hero-panel compact-hero">
        <div className="hero-copy">
          <div className="eyebrow"><Radar size={16} /> Operational dashboard</div>
          <h1>Live trend command center</h1>
          <p>Monitor momentum, sentiment, source diversity and regional diffusion from one workspace.</p>
        </div>
        <div className="hero-actions">
          <StatusPill status={data.liveStatus} />
          <button className="icon-button" onClick={refresh} title="Refresh data">
            <RefreshCw size={18} className={loading ? 'spin' : ''} />
          </button>
        </div>
      </section>
      <Filters filters={filters} setFilters={setFilters} query={query} setQuery={setQuery} />
      <KpiGrid kpis={data.kpis || []} />
      <section className="dashboard-grid">
        <div className="panel large">
          <PanelHeader icon={TrendingUp} title="Emerging Trends" action={`${visibleTrends.length} signals`} />
          <div className="trend-stack">
            {visibleTrends.map((trend) => <TrendCard key={trend.id} trend={trend} />)}
            {!visibleTrends.length && <div className="empty-state">No live trend signals for the selected filters.</div>}
          </div>
        </div>
        <div className="panel">
          <PanelHeader icon={BrainCircuit} title="Forecast" action={featured ? `${featured.forecast}%` : 'no signal'} />
          {featured ? (
            <>
              <ForecastChart series={featured.series || []} forecast={featured.forecast} />
              <div className="forecast-copy">
                <b>{featured.title}</b>
                <span>{featured.explanation}</span>
              </div>
            </>
          ) : (
            <div className="empty-state">Forecast appears after live articles produce a topic signal.</div>
          )}
        </div>
        <div className="panel region-panel">
          <PanelHeader icon={Globe2} title="Regional Heat" action={data.filters?.region || filters.region} />
          <RegionMap regions={data.regions || []} />
        </div>
        <div className="panel">
          <PanelHeader icon={Layers3} title="Source Mix" action={data.liveStatus} />
          <SourceList sources={data.sources || []} />
        </div>
        <div className="panel">
          <PanelHeader icon={DatabaseZap} title="Model Signals" action="Explainable" />
          <ModelSignals items={data.modelSignals || []} />
        </div>
        <div className="panel large">
          <PanelHeader icon={Newspaper} title="Current Live Articles" action={formatDate(data.generatedAt)} />
          <ArticleFeed articles={data.liveArticles || []} />
        </div>
      </section>
    </>
  );
}

function ExplorePage({ data, visibleTrends, query, setQuery }) {
  const watchlist = visibleTrends.filter((trend) => trend.momentum >= 75 || trend.risk !== 'Normal');
  return (
    <section className="page-grid">
      <div className="panel page-wide">
        <PanelHeader icon={Search} title="Trend Explorer" action={`${visibleTrends.length} matches`} />
        <div className="search-box full">
          <Search size={18} />
          <input value={query} onChange={(event) => setQuery(event.target.value)} placeholder="Search topic, tag, region or category" />
        </div>
        <div className="trend-stack padded">
          {visibleTrends.map((trend) => <TrendCard key={trend.id} trend={trend} />)}
        </div>
      </div>
      <div className="panel">
        <PanelHeader icon={ShieldCheck} title="Watchlist" action={`${watchlist.length} items`} />
        <InsightList
          items={watchlist.map((trend) => ({
            title: trend.title,
            meta: `${trend.region} / ${trend.category}`,
            score: trend.momentum,
          }))}
        />
      </div>
      <div className="panel">
        <PanelHeader icon={SlidersHorizontal} title="Decision Rules" action="business logic" />
        <div className="model-list">
          <article><strong>Market signal</strong><span>{'momentum >= 75'}</span><p>Send topic to strategy review.</p></article>
          <article><strong>Crisis signal</strong><span>sentiment below -10</span><p>Escalate for verification and communications.</p></article>
          <article><strong>Regional opportunity</strong><span>3+ related regions</span><p>Recommend segmented campaign testing.</p></article>
        </div>
      </div>
      <div className="panel">
        <PanelHeader icon={Activity} title="Current Source Health" action={data.liveStatus} />
        <SourceList sources={data.sources || []} />
      </div>
    </section>
  );
}

function AlertsPage({ filters }) {
  const [alerts, setAlerts] = useState([]);
  const [generatedAt, setGeneratedAt] = useState('');
  const [error, setError] = useState('');
  const [loading, setLoading] = useState(false);

  function load() {
    const params = new URLSearchParams({ region: filters.region, category: filters.category }).toString();
    setLoading(true);
    request(`${TRENDS_API}/alerts?${params}`)
      .then((payload) => {
        setAlerts(payload.alerts || []);
        setGeneratedAt(payload.generatedAt);
        setError('');
      })
      .catch((err) => setError(err.message))
      .finally(() => setLoading(false));
  }

  useEffect(load, [filters.region, filters.category]);

  const critical = alerts.filter((alert) => alert.severity === 'critical').length;
  const open = alerts.filter((alert) => alert.status === 'Open').length;

  return (
    <section className="page-grid">
      {error && <div className="alert page-wide"><AlertTriangle size={18} /> {error}</div>}
      <div className="kpi-grid page-wide admin-kpis">
        <KpiCard kpi={{ label: 'Open alerts', value: open, delta: 'needs action', tone: 'hot' }} index={0} />
        <KpiCard kpi={{ label: 'Critical', value: critical, delta: 'priority', tone: 'hot' }} index={1} />
        <KpiCard kpi={{ label: 'Total signals', value: alerts.length, delta: filters.region, tone: 'good' }} index={2} />
        <KpiCard kpi={{ label: 'Updated', value: generatedAt ? formatDate(generatedAt) : 'now', delta: loading ? 'refreshing' : 'live', tone: 'good' }} index={3} />
      </div>
      <div className="panel page-wide">
        <PanelHeader icon={Bell} title="Alert Center" action={`${filters.region} / ${filters.category}`} />
        <div className="alert-list">
          {alerts.map((item) => (
            <article key={item.id} className={`alert-item ${item.severity}`}>
              <div className="severity-mark">{item.severity}</div>
              <div>
                <strong>{item.title}</strong>
                <span>{item.region} / {item.category} / {item.owner}</span>
                <p>{item.recommendation}</p>
              </div>
              <ScoreRing value={item.score} label="score" />
              <span className="chip active">{item.status}</span>
            </article>
          ))}
          {!alerts.length && <div className="empty-state">No alert-level signals for the selected filters.</div>}
        </div>
      </div>
      <div className="panel">
        <PanelHeader icon={ShieldCheck} title="Escalation Playbook" action="admin rules" />
        <div className="model-list">
          <article><strong>Critical</strong><span>score above 88 or negative sentiment</span><p>Verify source evidence and notify the analyst lead.</p></article>
          <article><strong>High</strong><span>momentum above 78</span><p>Add to watchlist and compare with forecast movement.</p></article>
          <article><strong>Medium</strong><span>rising but not urgent</span><p>Keep the topic in the next report cycle.</p></article>
        </div>
      </div>
      <div className="panel">
        <PanelHeader icon={Clock} title="Operations Queue" action="workflow" />
        <InsightList
          items={alerts.slice(0, 4).map((item) => ({
            title: item.owner,
            meta: `${item.status} / ${item.title}`,
            score: item.score,
          }))}
        />
      </div>
    </section>
  );
}

function RegionsPage({ data, filters, setFilters }) {
  return (
    <section className="page-grid">
      <div className="panel page-wide">
        <PanelHeader icon={Globe2} title="Regional Intelligence" action={filters.region} />
        <div className="region-toolbar">
          {filtersConfig.region.map((region) => (
            <button key={region} className={filters.region === region ? 'chip active' : 'chip'} onClick={() => setFilters({ ...filters, region })}>
              {region}
            </button>
          ))}
        </div>
        <RegionMap regions={data.regions || []} />
      </div>
      <div className="panel">
        <PanelHeader icon={TrendingUp} title="Top Local Drivers" action="ranked" />
        <InsightList
          items={(data.regions || []).map((region) => ({
            title: region.topTrend,
            meta: `${region.name} / ${compact(region.volume)} mentions`,
            score: region.trendScore,
          }))}
        />
      </div>
      <div className="panel">
        <PanelHeader icon={BrainCircuit} title="Regional Strategy" action="recommended" />
        <div className="model-list">
          <article><strong>High score region</strong><span>launch monitoring alert</span><p>Use when score is above 80 and trend is rising.</p></article>
          <article><strong>Volatile sentiment</strong><span>human review</span><p>Use for policy, healthcare and crisis topics.</p></article>
          <article><strong>Growth cluster</strong><span>content localization</span><p>Use related regions for localized messaging.</p></article>
        </div>
      </div>
    </section>
  );
}

function ForecastLabPage({ filters, setFilters, data }) {
  const [forecast, setForecast] = useState(null);
  const [error, setError] = useState('');

  useEffect(() => {
    const params = new URLSearchParams({ region: filters.region, category: filters.category }).toString();
    request(`${TRENDS_API}/forecast?${params}`)
      .then((payload) => {
        setForecast(payload);
        setError('');
      })
      .catch((err) => setError(err.message));
  }, [filters.region, filters.category]);

  const points = forecast?.points || [];
  const series = points.map((point) => Number(point.score || 0));
  const drivers = forecast?.drivers || ['volume acceleration', 'source diversity', 'sentiment shift'];
  const firstPoint = points[0] || null;
  const lastPoint = points.at(-1) || null;
  const averageConfidence = points.length
    ? Math.round(points.reduce((sum, point) => sum + Number(point.confidence || 0), 0) / points.length)
    : 0;
  const trendDirection = firstPoint && lastPoint
    ? Number(lastPoint.score || 0) - Number(firstPoint.score || 0)
    : 0;
  const trendLabel = trendDirection > 3 ? 'rising' : trendDirection < -3 ? 'falling' : 'stable';

  return (
    <section className="page-grid">
      {error && <div className="alert page-wide"><AlertTriangle size={18} /> {error}</div>}
      <div className="panel page-wide">
        <PanelHeader icon={LineChart} title="Forecast Lab" action={`${filters.region} / ${filters.category}`} />
        <div className="region-toolbar">
          {filtersConfig.category.map((category) => (
            <button key={category} className={filters.category === category ? 'chip active' : 'chip'} onClick={() => setFilters({ ...filters, category })}>
              {category}
            </button>
          ))}
        </div>
        {series.length ? (
          <div className="forecast-lab-layout">
            <ForecastChart series={series} forecast={series.at(-1)} pointData={points} detailed />
            <aside className="forecast-explainer">
              <span className="section-kicker">Chart guide</span>
              <h3>{trendLabel} 14-day trend</h3>
              <p>
                The line shows predicted trend score from 0 to 100. Higher values mean the topic is expected to stay more visible in live sources.
              </p>
              <div className="forecast-stat-grid">
                <div>
                  <span>Start</span>
                  <strong>{Number(firstPoint?.score || 0)}%</strong>
                  <small>{firstPoint?.day || 'day 1'}</small>
                </div>
                <div>
                  <span>End</span>
                  <strong>{Number(lastPoint?.score || 0)}%</strong>
                  <small>{lastPoint?.day || 'day 14'}</small>
                </div>
                <div>
                  <span>Change</span>
                  <strong>{trendDirection > 0 ? '+' : ''}{trendDirection}</strong>
                  <small>score points</small>
                </div>
                <div>
                  <span>Confidence</span>
                  <strong>{averageConfidence}%</strong>
                  <small>average</small>
                </div>
              </div>
              <p className="forecast-note">{forecast?.explanation || 'Forecast combines velocity, source diversity, recency and sentiment.'}</p>
            </aside>
          </div>
        ) : (
          <div className="empty-state">No forecast points yet because the selected filter has no live topic signal.</div>
        )}
      </div>
      <div className="panel">
        <PanelHeader icon={BrainCircuit} title="Model Drivers" action="14 day view" />
        <div className="model-list">
          {drivers.map((driver) => (
            <article key={driver}><strong>{driver}</strong><span>active feature</span><p>{forecast?.explanation || 'Forecast combines velocity, baseline, spread and sentiment.'}</p></article>
          ))}
        </div>
      </div>
      <div className="panel">
        <PanelHeader icon={TrendingUp} title="Scenario Picks" action="from live trends" />
        <InsightList
          items={(data.trends || []).slice(0, 5).map((trend) => ({
            title: trend.title,
            meta: `${trend.stage} / forecast ${trend.forecast}%`,
            score: trend.forecast,
          }))}
        />
      </div>
    </section>
  );
}

function SourcesPage({ filters }) {
  const [sources, setSources] = useState([]);
  const [generatedAt, setGeneratedAt] = useState('');
  const [error, setError] = useState('');

  useEffect(() => {
    const params = new URLSearchParams({
      region: filters.region,
      category: filters.category,
      platform: filters.platform,
    }).toString();
    request(`${TRENDS_API}/sources?${params}`)
      .then((payload) => {
        setSources(payload.sources || []);
        setGeneratedAt(payload.generatedAt);
        setError('');
      })
      .catch((err) => setError(err.message));
  }, [filters.region, filters.category, filters.platform]);

  const online = sources.filter((source) => source.status === 'online').length;
  const quality = Math.round(sources.reduce((sum, source) => sum + source.quality, 0) / Math.max(1, sources.length));

  return (
    <section className="page-grid">
      {error && <div className="alert page-wide"><AlertTriangle size={18} /> {error}</div>}
      <div className="kpi-grid page-wide admin-kpis">
        <KpiCard kpi={{ label: 'Online feeds', value: online, delta: `${sources.length} configured`, tone: 'good' }} index={0} />
        <KpiCard kpi={{ label: 'Avg quality', value: `${quality}%`, delta: 'data score', tone: 'good' }} index={1} />
        <KpiCard kpi={{ label: 'Records', value: compact(sources.reduce((sum, source) => sum + source.records, 0)), delta: 'latest pull', tone: 'hot' }} index={2} />
        <KpiCard kpi={{ label: 'Updated', value: generatedAt ? formatDate(generatedAt) : 'now', delta: filters.platform, tone: 'good' }} index={3} />
      </div>
      <div className="panel page-wide">
        <PanelHeader icon={ServerCog} title="Data Source Health" action="pipeline monitor" />
        <div className="source-health-grid">
          {sources.map((source) => (
            <article key={source.source} className="source-health-card">
              <div>
                <strong>{source.source}</strong>
                <span className={source.status === 'online' ? 'status-line' : 'status-line warn'}>
                  {source.status === 'online' ? <Check size={16} /> : <AlertTriangle size={16} />}
                  {source.status}
                </span>
              </div>
              <MetricBar label="quality" value={source.quality} />
              <div className="source-meta">
                <span><Gauge size={15} /> {source.latencyMs} ms</span>
                <span><Clock size={15} /> {source.freshnessMinutes} min</span>
                <span><DatabaseZap size={15} /> {compact(source.records)}</span>
              </div>
              <p>{source.issue}</p>
            </article>
          ))}
          {!sources.length && <div className="empty-state">No live source records for the selected filters.</div>}
        </div>
      </div>
      <div className="panel">
        <PanelHeader icon={DatabaseZap} title="Quality Rules" action="validation" />
        <div className="model-list">
          <article><strong>Freshness</strong><span>under 30 minutes</span><p>Fresh data increases forecast confidence.</p></article>
          <article><strong>Sample size</strong><span>records per source</span><p>Low volume sources are marked degraded.</p></article>
        </div>
      </div>
      <div className="panel">
        <PanelHeader icon={Layers3} title="Live Connectors" action="configured" />
        <div className="model-list">
          <article><strong>GDELT DOC API</strong><span>primary</span><p>Queries global news articles for current trend evidence.</p></article>
          <article><strong>Hacker News Algolia</strong><span>backup</span><p>Provides technology-heavy live stories when GDELT has no matches.</p></article>
        </div>
      </div>
    </section>
  );
}

function ReportsPage({ data, filters }) {
  const [history, setHistory] = useState([]);
  const [error, setError] = useState('');

  useEffect(() => {
    request(`${TRENDS_API}/history`)
      .then((payload) => setHistory(payload.snapshots || []))
      .catch((err) => setError(err.message));
  }, []);

  const reportLines = [
    `Region: ${filters.region}`,
    `Category: ${filters.category}`,
    `Live status: ${data.liveStatus}`,
    `Top trend: ${(data.trends || [])[0]?.title || 'n/a'}`,
    `Generated: ${formatDate(data.generatedAt)}`,
  ];

  return (
    <section className="page-grid">
      <div className="panel page-wide">
        <PanelHeader icon={FileText} title="Executive Report" action="auto-generated" />
        <div className="report-box">
          {reportLines.map((line) => <p key={line}>{line}</p>)}
        </div>
      </div>
      <div className="panel">
        <PanelHeader icon={DatabaseZap} title="Saved Snapshots" action={`${history.length} latest`} />
        {error && <div className="alert compact"><AlertTriangle size={16} /> {error}</div>}
        <div className="snapshot-list">
          {history.map((snapshot) => (
            <article key={snapshot.id}>
              <strong>{snapshot.region} / {snapshot.category}</strong>
              <span>{snapshot.liveStatus} / {formatDate(snapshot.generatedAt)}</span>
            </article>
          ))}
          {!history.length && <div className="empty-state">Snapshots will appear after dashboard requests are stored.</div>}
        </div>
      </div>
      <div className="panel">
        <PanelHeader icon={Newspaper} title="Evidence Feed" action={`${(data.liveArticles || []).length} links`} />
        <ArticleFeed articles={data.liveArticles || []} />
      </div>
    </section>
  );
}

function AdminPage({ currentUser, onSelfDeleted }) {
  const [summary, setSummary] = useState(null);
  const [settings, setSettings] = useState([]);
  const [users, setUsers] = useState([]);
  const [error, setError] = useState('');

  function load() {
    Promise.all([
      request(`${ADMIN_API}/summary`),
      request(`${ADMIN_API}/settings`),
      request(`${ADMIN_API}/users`),
    ])
      .then(([summaryPayload, settingsPayload, usersPayload]) => {
        setSummary(summaryPayload);
        setSettings(settingsPayload.settings || []);
        setUsers(usersPayload.users || []);
        setError('');
      })
      .catch((err) => setError(err.message));
  }

  useEffect(load, []);

  function updateSetting(key, value) {
    request(`${ADMIN_API}/settings/${key}`, {
      method: 'PATCH',
      body: JSON.stringify({ value }),
    }).then(load).catch((err) => setError(err.message));
  }

  function editSetting(key, value) {
    setSettings((items) => items.map((item) => (item.key === key ? { ...item, value } : item)));
  }

  function updateUser(id, patch) {
    request(`${ADMIN_API}/users/${id}`, {
      method: 'PATCH',
      body: JSON.stringify(patch),
    }).then(load).catch((err) => setError(err.message));
  }

  function deleteUser(item) {
    const confirmed = window.confirm(`Delete ${item.email}? This will also revoke active sessions.`);
    if (!confirmed) return;
    request(`${ADMIN_API}/users/${item.id}`, { method: 'DELETE' })
      .then(() => {
        if (item.id === currentUser.id) {
          onSelfDeleted();
          return;
        }
        load();
      })
      .catch((err) => setError(err.message));
  }

  function settingControl(setting) {
    if (setting.key === 'system.mode') {
      return (
        <select value={setting.value} onChange={(event) => editSetting(setting.key, event.target.value)}>
          <option value="research">research</option>
          <option value="production">production</option>
        </select>
      );
    }
    if (setting.type === 'boolean') {
      return (
        <select value={setting.value} onChange={(event) => editSetting(setting.key, event.target.value)}>
          <option value="true">true</option>
          <option value="false">false</option>
        </select>
      );
    }
    return (
      <input
        type={setting.type === 'number' ? 'number' : 'text'}
        value={setting.value}
        onChange={(event) => editSetting(setting.key, event.target.value)}
      />
    );
  }

  return (
    <section className="page-grid">
      {error && <div className="alert page-wide"><AlertTriangle size={18} /> {error}</div>}
      <div className="kpi-grid page-wide admin-kpis">
        <KpiCard kpi={{ label: 'Users', value: summary?.users ?? 0, delta: 'accounts', tone: 'good' }} index={1} />
        <KpiCard kpi={{ label: 'Snapshots', value: summary?.snapshots ?? 0, delta: 'stored', tone: 'hot' }} index={0} />
        <KpiCard kpi={{ label: 'Articles', value: summary?.liveArticles ?? 0, delta: 'evidence', tone: 'good' }} index={2} />
        <KpiCard kpi={{ label: 'Mode', value: summary?.systemMode || 'n/a', delta: 'system', tone: 'good' }} index={3} />
      </div>
      <div className="panel page-wide">
        <PanelHeader icon={Settings} title="Application Settings" action="editable" />
        <div className="settings-list">
          {settings.map((setting) => (
            <label key={setting.key}>
              <div>
                <strong>{setting.key}</strong>
                <span>{setting.description}</span>
              </div>
              <div className="setting-actions">
                {settingControl(setting)}
                <button type="button" className="chip active" onClick={() => updateSetting(setting.key, setting.value)}>
                  Save
                </button>
              </div>
            </label>
          ))}
        </div>
      </div>
      <div className="panel page-wide">
        <PanelHeader icon={Users} title="User Management" action={`${users.length} accounts`} />
        <div className="user-table">
          {users.map((item) => (
            <article key={item.id}>
              <div>
                <strong>{item.name}</strong>
                <span>{item.email}</span>
              </div>
              <select value={item.role} onChange={(event) => updateUser(item.id, { role: event.target.value })}>
                <option value="USER">USER</option>
                <option value="ADMIN">ADMIN</option>
              </select>
              <button className={item.active ? 'chip active' : 'chip'} onClick={() => updateUser(item.id, { active: !item.active })}>
                {item.active ? 'Active' : 'Disabled'}
              </button>
              <button className="danger-icon" onClick={() => deleteUser(item)} title="Delete user">
                <Trash2 size={16} />
              </button>
            </article>
          ))}
        </div>
      </div>
    </section>
  );
}

function AccountPage({ user, onUserChange }) {
  const [form, setForm] = useState({ name: user.name, email: user.email });
  const [status, setStatus] = useState('');
  const [error, setError] = useState('');

  function saveProfile(event) {
    event.preventDefault();
    setError('');
    setStatus('');
    request(`${AUTH_API}/me`, {
      method: 'PATCH',
      body: JSON.stringify(form),
    })
      .then((profile) => {
        onUserChange(profile);
        setStatus('Profile updated');
      })
      .catch((err) => setError(err.message));
  }

  return (
    <section className="page-grid">
      <div className="panel">
        <PanelHeader icon={User} title="Profile" action={user.role} />
        <div className="account-card">
          <div className="avatar large-avatar">{initials(user.name)}</div>
          <h2>{user.name}</h2>
          <p>{user.email}</p>
          <span className="status-line"><CheckCircle2 size={16} /> Account active</span>
        </div>
      </div>
      <form className="panel profile-form" onSubmit={saveProfile}>
        <PanelHeader icon={Save} title="Edit Profile" action="backend saved" />
        <label>
          Name
          <input value={form.name} onChange={(event) => setForm({ ...form, name: event.target.value })} />
        </label>
        <label>
          Email
          <input type="email" value={form.email} onChange={(event) => setForm({ ...form, email: event.target.value })} />
        </label>
        {error && <div className="alert compact"><AlertTriangle size={16} /> {error}</div>}
        {status && <div className="success-message"><CheckCircle2 size={16} /> {status}</div>}
        <button className="primary-button">
          Save profile
          <Save size={17} />
        </button>
      </form>
      <div className="panel">
        <PanelHeader icon={Lock} title="Access Model" action="role based" />
        <div className="model-list">
          <article><strong>USER</strong><span>dashboard, explore, regions, reports</span><p>Can monitor and prepare analytical outputs.</p></article>
          <article><strong>ADMIN</strong><span>all user features plus settings</span><p>Can configure the platform and manage users.</p></article>
        </div>
      </div>
    </section>
  );
}

function Filters({ filters, setFilters, query, setQuery }) {
  return (
    <section className="control-bar" aria-label="Trend filters">
      <div className="search-box">
        <Search size={18} />
        <input value={query} onChange={(event) => setQuery(event.target.value)} placeholder="Search trends, tags, regions" />
      </div>
      {Object.entries(filtersConfig).map(([key, values]) => (
        <label key={key} className="select-field">
          <span>{key}</span>
          <select value={filters[key]} onChange={(event) => setFilters((current) => ({ ...current, [key]: event.target.value }))}>
            {values.map((value) => <option key={value} value={value}>{value}</option>)}
          </select>
        </label>
      ))}
    </section>
  );
}

function KpiGrid({ kpis }) {
  return (
    <section className="kpi-grid">
      {kpis.map((kpi, index) => <KpiCard key={kpi.label} kpi={kpi} index={index} />)}
    </section>
  );
}

function StatusPill({ status }) {
  const live = status?.startsWith('live');
  return (
    <span className={`status-pill ${live ? 'live' : 'offline'}`}>
      <span />
      {status || 'not loaded'}
    </span>
  );
}

function KpiCard({ kpi, index }) {
  const icons = [Activity, Globe2, Sparkles, Radar];
  const Icon = icons[index % icons.length];
  return (
    <article className={`kpi-card ${kpi.tone}`}>
      <Icon size={20} />
      <span>{kpi.label}</span>
      <strong>{kpi.value}</strong>
      <small>{kpi.delta}</small>
    </article>
  );
}

function PanelHeader({ icon: Icon, title, action }) {
  return (
    <div className="panel-header">
      <h2><Icon size={18} /> {title}</h2>
      <span>{action}</span>
    </div>
  );
}

function TrendCard({ trend }) {
  return (
    <article className="trend-card">
      <div className="trend-main">
        <div>
          <div className="trend-meta">
            <span>{trend.category}</span>
            <span>{trend.stage}</span>
            <span>{trend.region}</span>
          </div>
          <h3>{trend.title}</h3>
          <p>{trend.explanation}</p>
        </div>
        <ScoreRing value={trend.momentum} label="momentum" />
      </div>
      <div className="trend-bars">
        <MetricBar label="forecast" value={trend.forecast} />
        <MetricBar label="confidence" value={trend.confidence} />
        <MetricBar label="sentiment" value={Math.max(0, trend.sentiment + 50)} suffix={trend.sentiment > 0 ? `+${trend.sentiment}` : trend.sentiment} />
      </div>
      <div className="trend-footer">
        <span><BarChart3 size={15} /> {compact(trend.volume)} mentions</span>
        <span><ArrowUpRight size={15} /> +{Math.round(trend.growth)}%</span>
        <span><ShieldCheck size={15} /> {trend.risk}</span>
      </div>
      <div className="tag-row">
        {(trend.hashtags || []).map((tag) => <span key={tag}>{tag}</span>)}
      </div>
    </article>
  );
}

function ScoreRing({ value, label }) {
  const degrees = `${Math.min(100, Math.max(0, value || 0)) * 3.6}deg`;
  return (
    <div className="score-ring" style={{ '--score': degrees }}>
      <strong>{value || 0}</strong>
      <span>{label}</span>
    </div>
  );
}

function MetricBar({ label, value, suffix }) {
  const safeValue = Math.min(100, Math.max(0, value || 0));
  return (
    <div className="metric-bar">
      <div>
        <span>{label}</span>
        <b>{suffix ?? `${value}%`}</b>
      </div>
      <i><em style={{ width: `${safeValue}%` }} /></i>
    </div>
  );
}

function ForecastChart({ series, forecast, pointData = [], detailed = false }) {
  const values = series.length ? series : [21, 28, 36, 42, 50, 58, 63, 71, 79, forecast || 82];
  const width = 420;
  const height = 176;
  const coordinates = values.map((value, index) => {
    const x = (index / Math.max(1, values.length - 1)) * width;
    const y = height - (value / 100) * height;
    return { x, y, value, index, data: pointData[index] };
  });
  const path = coordinates.map((point, index) => {
    const x = point.x;
    const y = point.y;
    return `${index === 0 ? 'M' : 'L'} ${x.toFixed(1)} ${y.toFixed(1)}`;
  }).join(' ');
  const labelIndexes = detailed
    ? new Set([0, Math.floor((values.length - 1) / 2), values.length - 1])
    : new Set();
  const pointSummary = detailed
    ? coordinates.filter((point) => point.index % 3 === 0 || point.index === values.length - 1)
    : [];

  return (
    <div className={detailed ? 'chart-wrap detailed-chart' : 'chart-wrap'}>
      <svg viewBox={`0 0 ${width} ${height}`} role="img" aria-label="Forecast line chart">
        <defs>
          <linearGradient id="lineGradient" x1="0" x2="1">
            <stop offset="0%" stopColor="#0f9f8f" />
            <stop offset="55%" stopColor="#f59e0b" />
            <stop offset="100%" stopColor="#e25555" />
          </linearGradient>
        </defs>
        {[0, 1, 2, 3, 4].map((line) => <path key={line} className="grid-line" d={`M 0 ${line * 44} H ${width}`} />)}
        {detailed && [100, 75, 50, 25, 0].map((tick) => (
          <text key={tick} className="chart-axis-label" x="4" y={height - (tick / 100) * height + 12}>{tick}</text>
        ))}
        <path className="area" d={`${path} L ${width} ${height} L 0 ${height} Z`} />
        <path className="forecast-line" d={path} />
        {detailed && coordinates.map((point) => (
          <g key={point.index}>
            <circle className="forecast-point" cx={point.x} cy={point.y} r="4.5" />
            {labelIndexes.has(point.index) && (
              <g>
                <rect
                  className="forecast-point-label-bg"
                  x={Math.min(Math.max(point.x - 25, 4), width - 54)}
                  y={Math.max(point.y - 34, 4)}
                  width="50"
                  height="22"
                  rx="6"
                />
                <text
                  className="forecast-point-label"
                  x={Math.min(Math.max(point.x, 29), width - 29)}
                  y={Math.max(point.y - 19, 19)}
                >
                  {Math.round(point.value)}%
                </text>
              </g>
            )}
          </g>
        ))}
      </svg>
      {detailed && (
        <div className="forecast-point-strip">
          {pointSummary.map((point) => (
            <article key={point.index}>
              <strong>Day {point.index + 1}</strong>
              <span>{Math.round(point.value)} score</span>
              <small>{point.data?.confidence ?? 0}% confidence</small>
            </article>
          ))}
        </div>
      )}
    </div>
  );
}

function RegionMap({ regions }) {
  if (!regions.length) {
    return <div className="empty-state">No region evidence from live articles for the selected filters.</div>;
  }
  return (
    <div className="region-list">
      {regions.map((region) => (
        <article key={region.code} className="region-item">
          <div className="region-pin"><MapPin size={16} /></div>
          <div>
            <strong>{region.name}</strong>
            <span>{region.topTrend} / {region.forecast}</span>
          </div>
          <ScoreRing value={region.trendScore} label="score" />
        </article>
      ))}
    </div>
  );
}

function SourceList({ sources }) {
  if (!sources.length) {
    return <div className="empty-state">No live source records for this filter.</div>;
  }
  return (
    <div className="source-list">
      {sources.map((source) => (
        <MetricBar key={source.source} label={`${source.source} / velocity ${source.velocity}`} value={source.share} suffix={`${source.share}%`} />
      ))}
    </div>
  );
}

function ModelSignals({ items }) {
  if (!items.length) {
    return <div className="empty-state">Model diagnostics will appear after the backend responds.</div>;
  }
  return (
    <div className="model-list">
      {items.map((item) => (
        <article key={item.name}>
          <strong>{item.name}</strong>
          <span>{item.value}</span>
          <p>{item.description}</p>
        </article>
      ))}
    </div>
  );
}

function ArticleFeed({ articles }) {
  if (!articles.length) {
    return <div className="empty-state">Live articles will appear when backend reaches external sources.</div>;
  }
  return (
    <div className="article-feed">
      {articles.map((article) => (
        <a key={article.url} href={article.url} target="_blank" rel="noreferrer">
          <Newspaper size={17} />
          <span>{article.title}</span>
          <small>{article.domain || article.sourceCountry || 'source'} / {formatDate(article.seenAt)}</small>
        </a>
      ))}
    </div>
  );
}

function InsightList({ items }) {
  if (!items.length) return <div className="empty-state">No matching signals yet.</div>;
  return (
    <div className="insight-list">
      {items.map((item) => (
        <article key={`${item.title}-${item.meta}`}>
          <div>
            <strong>{item.title}</strong>
            <span>{item.meta}</span>
          </div>
          <ScoreRing value={item.score} label="score" />
        </article>
      ))}
    </div>
  );
}

function LoadingScreen() {
  return (
    <main className="auth-shell">
      <section className="auth-card loading-card">
        <RefreshCw className="spin" />
        <strong>Loading workspace</strong>
      </section>
    </main>
  );
}

function compact(value) {
  if (!Number.isFinite(value)) return '0';
  if (value > 999999) return `${(value / 1000000).toFixed(1)}M`;
  if (value > 999) return `${(value / 1000).toFixed(1)}K`;
  return value;
}

function formatDate(value) {
  if (!value) return 'now';
  return new Intl.DateTimeFormat('en', { month: 'short', day: '2-digit', hour: '2-digit', minute: '2-digit' }).format(new Date(value));
}

function initials(name) {
  return (name || 'U').split(/\s+/).slice(0, 2).map((part) => part[0]).join('').toUpperCase();
}

function titleForPage(page) {
  return {
    dashboard: 'Dashboard',
    explore: 'Trend Explorer',
    alerts: 'Alert Center',
    regions: 'Regional Analytics',
    forecast: 'Forecast Lab',
    sources: 'Data Sources',
    reports: 'Reports',
    admin: 'Admin Panel',
    account: 'Account',
  }[page] || 'Dashboard';
}

export default App;
