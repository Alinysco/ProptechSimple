'use strict';

document.addEventListener('DOMContentLoaded', () => {
  if (typeof Chart === 'undefined') {
    return;
  }

  Chart.defaults.color = '#4A3A32';
  Chart.defaults.font.family = "'Segoe UI', system-ui, -apple-system, sans-serif";
  const formatMad = value => `${new Intl.NumberFormat('fr-FR', { maximumFractionDigits: 0 }).format(Number(value || 0))} MAD`;
  const tooltipOptions = {
    backgroundColor: '#342923',
    titleColor: '#FFFCF8',
    bodyColor: '#FFFCF8',
    footerColor: '#FFFCF8',
    callbacks: {
      label: context => context.chart.config.type === 'bar'
        ? `${context.dataset.label || context.label}: ${formatMad(context.parsed?.y ?? context.parsed)}`
        : `${context.label}: ${context.parsed}`
    }
  };

  const mensuelCanvas = document.getElementById('chart-finances-mensuelles');
  if (mensuelCanvas && Array.isArray(window.proptechSeriesMensuelles)) {
    const series = window.proptechSeriesMensuelles;
    if (series.length > 0) {
      new Chart(mensuelCanvas, {
        type: 'bar',
        data: {
          labels: series.map(s => s.mois),
          datasets: [
            {
              label: 'Loyers attendus (MAD)',
              data: series.map(s => Number(s.loyersAttendus || 0)),
              backgroundColor: '#D4A46A',
              borderRadius: 7,
              maxBarThickness: 40
            },
            {
              label: 'Revenus confirmés (MAD)',
              data: series.map(s => Number(s.revenusConfirmes || 0)),
              backgroundColor: '#2E7D54',
              borderRadius: 7,
              maxBarThickness: 40
            },
            {
              label: 'Impayés (MAD)',
              data: series.map(s => Number(s.impayes || 0)),
              backgroundColor: '#B42332',
              borderRadius: 7,
              maxBarThickness: 40
            },
            {
              label: 'Coûts interventions (MAD)',
              data: series.map(s => Number(s.coutInterventions || 0)),
              backgroundColor: '#6B232C',
              borderRadius: 7,
              maxBarThickness: 40
            }
          ]
        },
        options: {
          responsive: true,
          maintainAspectRatio: false,
          plugins: {
            tooltip: tooltipOptions,
            legend: {
              position: 'bottom',
              labels: {
                usePointStyle: true,
                pointStyle: 'circle',
                padding: 16
              }
            }
          },
          scales: {
            y: {
              beginAtZero: true,
              border: { display: false },
              grid: { color: '#EFE6DA' },
              ticks: { callback: value => formatMad(value) }
            },
            x: {
              border: { display: false },
              grid: { display: false }
            }
          }
        }
      });
    }
  }

  const occupationCanvas = document.getElementById('chart-occupation');
  if (occupationCanvas && window.proptechOccupation) {
    const { occupes, vacants } = window.proptechOccupation;
    if ((occupes + vacants) > 0) {
      new Chart(occupationCanvas, {
        type: 'doughnut',
        data: {
          labels: ['Biens occupés', 'Biens vacants'],
          datasets: [{
            data: [occupes, vacants],
            backgroundColor: ['#2E7D54', '#E8D8C3'],
            borderColor: ['#FFFCF8', '#FFFCF8'],
            borderWidth: 2
          }]
        },
        options: {
          responsive: true,
          maintainAspectRatio: false,
          cutout: '70%',
          plugins: {
            tooltip: tooltipOptions,
            legend: {
              position: 'bottom',
              labels: {
                usePointStyle: true,
                pointStyle: 'circle',
                padding: 16
              }
            }
          }
        },
        plugins: [{
            id: 'occupationCenter',
            afterDraw(chart) {
              const total = occupes + vacants;
              const taux = total ? Math.round((occupes / total) * 100) : 0;
              const { ctx, chartArea } = chart;
              if (!chartArea) return;
              ctx.save();
              ctx.fillStyle = '#342923';
              ctx.font = "700 1.35rem 'Segoe UI', system-ui, sans-serif";
              ctx.textAlign = 'center';
              ctx.textBaseline = 'middle';
              ctx.fillText(`${taux}%`, (chartArea.left + chartArea.right) / 2, (chartArea.top + chartArea.bottom) / 2);
              ctx.restore();
            }
          }]
      });
    }
  }
});
