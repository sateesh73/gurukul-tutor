const services = [
  { name: 'Auth Service', port: '8040', desc: 'Keycloak OAuth2, companies, users & access levels' },
  { name: 'Course Service', port: '8041', desc: 'Courses, modules, text/video lessons & certificates' },
  { name: 'Subscription Service', port: '8042', desc: 'Platform products, company & student subscriptions' },
  { name: 'Keycloak', port: '8081', desc: 'OIDC identity provider & multi-tenant JWT issuer' },
]

export function HomePage() {
  return (
    <div className="space-y-8">
      <div>
        <h1 className="text-3xl font-bold tracking-tight text-white">
          Multi-Tenant Learning Platform
        </h1>
        <p className="mt-2 text-slate-400">
          Production-ready React + Vite + Tailwind CSS frontend connected to Gurukul microservices.
        </p>
      </div>

      <div className="grid gap-4 sm:grid-cols-2">
        {services.map((svc) => (
          <div
            key={svc.name}
            className="rounded-xl border border-slate-800 bg-slate-900/60 p-5 flex flex-col justify-between"
          >
            <div className="flex items-center justify-between">
              <h2 className="text-lg font-semibold text-white">{svc.name}</h2>
              <span className="text-xs font-mono px-2.5 py-1 rounded-full bg-emerald-500/10 text-emerald-400 border border-emerald-500/20">
                :{svc.port}
              </span>
            </div>
            <p className="mt-2 text-sm text-slate-400">{svc.desc}</p>
          </div>
        ))}
      </div>
    </div>
  )
}
