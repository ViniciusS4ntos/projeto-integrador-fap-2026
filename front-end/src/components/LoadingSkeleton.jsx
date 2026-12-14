export function DetailsSkeleton() {
  return (
    <div className="mx-auto max-w-6xl animate-pulse px-4 pt-8">
      <div className="h-4 w-32 rounded bg-gray-200" />
      <div className="mt-4 h-28 rounded-3xl border border-gray-200 bg-white p-6">
        <div className="h-6 w-56 rounded bg-gray-200" />
        <div className="mt-3 h-4 w-80 rounded bg-gray-100" />
      </div>
      <div className="mt-6 flex gap-3 border-b border-gray-200 pb-3">
        {[1, 2, 3, 4, 5].map((i) => (
          <div key={i} className="h-5 w-28 rounded bg-gray-200" />
        ))}
      </div>
      <div className="mt-6 grid gap-3 rounded-3xl border border-gray-200 bg-white p-6 sm:grid-cols-5">
        {[1, 2, 3, 4, 5].map((i) => (
          <div key={i} className="h-24 rounded-2xl bg-gray-100" />
        ))}
      </div>
    </div>
  );
}

export function TableSkeleton({ rows = 3 }) {
  return (
    <div className="animate-pulse overflow-hidden rounded-3xl border border-gray-200 bg-white p-6">
      <div className="space-y-4">
        {Array.from({ length: rows }).map((_, idx) => (
          <div key={idx} className="flex items-center justify-between gap-4">
            <div className="h-4 w-1/3 rounded bg-gray-200" />
            <div className="h-4 w-20 rounded bg-gray-100" />
            <div className="h-4 w-32 rounded bg-gray-100" />
            <div className="h-8 w-24 rounded-full bg-gray-200" />
          </div>
        ))}
      </div>
    </div>
  );
}
