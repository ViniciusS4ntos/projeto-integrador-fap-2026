import { driver } from 'driver.js';
import 'driver.js/dist/driver.css';

export const TOUR_STORAGE_KEY = 'terabits_tour_done';

function isVisible(selector) {
  const el = document.querySelector(selector);
  if (!el) return false;
  const rect = el.getBoundingClientRect();
  return rect.width > 0 && rect.height > 0;
}

export function startDashboardTour({ force = false } = {}) {
  if (!force && localStorage.getItem(TOUR_STORAGE_KEY) === 'true') {
    return null;
  }

  const candidateSteps = [
    {
      element: '[data-tour="vps-status"]',
      popover: {
        title: 'Servidor de Execução Local',
        description:
          'Cada projeto publicado recebe automaticamente uma porta dedicada entre 4000 e 4020 na VPS simulada em Docker.',
        side: 'bottom',
        align: 'center',
      },
    },
    {
      element: '[data-tour="search-filters"]',
      popover: {
        title: 'Busca e Filtros em Tempo Real',
        description:
          'Encontre projetos pelo nome ou repositório e filtre rapidamente por status (Online, Em andamento ou Erro).',
        side: 'bottom',
        align: 'start',
      },
    },
    {
      element: '[data-tour="new-project-btn"]',
      popover: {
        title: 'Novo Projeto em 1 Clique',
        description:
          'Conecte seu repositório GitHub com Dockerfile, cadastre variáveis secretas (AES-256-GCM) e dispare o deploy automatizado.',
        side: 'bottom',
        align: 'end',
      },
    },
    {
      element: '[data-tour="tour-replay-btn"]',
      popover: {
        title: 'Rever este Guia',
        description:
          'Clique aqui sempre que quiser repetir o tour guiado da plataforma.',
        side: 'bottom',
        align: 'end',
      },
    },
  ];

  const steps = candidateSteps.filter((step) => isVisible(step.element));
  if (steps.length === 0) return null;

  const tour = driver({
    showProgress: true,
    allowClose: true,
    animate: true,
    overlayOpacity: 0.65,
    stagePadding: 8,
    stageRadius: 14,
    popoverClass: 'fullfast-tour-popover',
    nextBtnText: 'Próximo',
    prevBtnText: 'Anterior',
    doneBtnText: 'Concluir',
    progressText: '{{current}} de {{total}}',
    steps,
    onDestroyed: () => {
      localStorage.setItem(TOUR_STORAGE_KEY, 'true');
    },
  });

  tour.drive();
  return tour;
}
