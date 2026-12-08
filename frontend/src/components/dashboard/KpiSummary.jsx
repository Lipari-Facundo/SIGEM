import React from 'react';

export default function KpiSummary({ items = [], className = '', itemClassName = '' }) {
  return (
    <div className={className} style={{ ...S.grid, ...(className ? { display: 'contents' } : {}) }}>
      {items.map((item) => (
        <article key={item.title} className={itemClassName} style={S.card} tabIndex={0} aria-label={`${item.title}: ${item.value}`}>
          <div style={S.topRow}>
            <div style={S.meta}>{item.icon}</div>
            <div style={S.trend}>{item.subtitle}</div>
          </div>
          <p style={S.title}>{item.title}</p>
          <div style={S.value}>{item.value}</div>
        </article>
      ))}
    </div>
  );
}

const S = {
  grid: { display: 'grid', gridTemplateColumns: 'repeat(auto-fit, minmax(150px, 1fr))', gap: '10px' },
  card: { background: 'var(--color-surface)', borderRadius: '16px', padding: '12px 14px', boxShadow: '0 8px 18px rgba(15, 42, 42, 0.04)', border: '1px solid var(--color-surface-hover)', minHeight: '110px', display: 'grid', gap: '8px', transition: 'transform 0.2s ease, box-shadow 0.2s ease' },
  topRow: { display: 'flex', justifyContent: 'space-between', gap: '10px', alignItems: 'center' },
  meta: { width: '34px', height: '34px', display: 'grid', placeItems: 'center', borderRadius: '14px', background: 'var(--color-info-soft)', fontSize: '16px' },
  trend: { textAlign: 'right', fontSize: '0.85rem', color: 'var(--color-text-secondary)' },
  title: { margin: 0, fontSize: '11px', fontWeight: 700, color: 'var(--color-text-secondary)', textTransform: 'uppercase', letterSpacing: '0.9px' },
  value: { fontSize: '1.8rem', fontWeight: 800, color: 'var(--color-text-primary)', lineHeight: 1 },
};
