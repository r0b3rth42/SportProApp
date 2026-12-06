-- =====================================================================
-- Módulo 8 · Post-partido IA (pantallas 8.01 Resumen con IA y 8.02 Aprobación)
--
-- Crea:
--   * resumen_partido -> un resumen por partido: texto generado y texto aprobado
--
-- El texto generado y el aprobado se guardan por separado para poder medir
-- cuánto editó el entrenador. La lógica (generar, límite de regeneraciones,
-- aprobar) está en la app, en ResumenPartidoRepository y su ViewModel.
-- Se puede volver a ejecutar sin duplicar objetos.
-- =====================================================================

BEGIN;

CREATE TABLE IF NOT EXISTS public.resumen_partido (
  partido_id bigint NOT NULL,
  texto_generado text NOT NULL,
  texto_aprobado text,
  estado character varying NOT NULL DEFAULT 'BORRADOR',
  generado_con_ia boolean NOT NULL DEFAULT false,
  regeneraciones integer NOT NULL DEFAULT 0,
  generado_por character varying,
  aprobado_por character varying,
  aprobado_en timestamp with time zone,
  creado_en timestamp with time zone NOT NULL DEFAULT now(),
  actualizado_en timestamp with time zone NOT NULL DEFAULT now(),
  CONSTRAINT resumen_partido_pkey PRIMARY KEY (partido_id),   -- un resumen por partido
  CONSTRAINT resumen_partido_partido_id_fkey FOREIGN KEY (partido_id) REFERENCES public.partido(id) ON DELETE CASCADE,
  CONSTRAINT resumen_partido_estado_check CHECK (estado IN ('BORRADOR', 'APROBADO'))
);

ALTER TABLE public.resumen_partido DISABLE ROW LEVEL SECURITY;

COMMIT;

NOTIFY pgrst, 'reload schema';
