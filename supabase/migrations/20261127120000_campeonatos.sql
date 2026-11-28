-- =====================================================================
-- Módulo 10 · Campeonatos (pantallas 10.01 a 10.14)
--
-- Crea / modifica:
--   * campeonato        -> datos de la publicación (organizador, cupos, cierre, monto, premio, sede)
--   * campeonato_club   -> clubes inscritos (uno por campeonato) y su pago simulado
--   * campeonato_llave  -> cruces de la eliminatoria, por club
--
-- La lógica (inscribir, sortear, iniciar y cerrar partidos, avanzar en la llave)
-- está en la app, en CampeonatoRepository. Aquí solo hay estructura y restricciones.
-- No cambia la estructura de equipos, partido ni partido_equipo.
-- Se puede volver a ejecutar sin duplicar objetos.
-- =====================================================================

BEGIN;

-- ---------------------------------------------------------------------
-- 1. Campeonato: datos de la publicación
--    Las filas antiguas (ej. "Campeonato Oficial 2025") quedan con
--    academia_organizadora_id vacío: así se distinguen de los campeonatos reales.
-- ---------------------------------------------------------------------
ALTER TABLE public.campeonato ADD COLUMN IF NOT EXISTS academia_organizadora_id uuid;
ALTER TABLE public.campeonato ADD COLUMN IF NOT EXISTS categoria character varying;
ALTER TABLE public.campeonato ADD COLUMN IF NOT EXISTS cupos smallint;
ALTER TABLE public.campeonato ADD COLUMN IF NOT EXISTS fecha_cierre_inscripcion timestamp with time zone;
ALTER TABLE public.campeonato ADD COLUMN IF NOT EXISTS monto_inscripcion numeric(10,2);
ALTER TABLE public.campeonato ADD COLUMN IF NOT EXISTS premio numeric(10,2);
ALTER TABLE public.campeonato ADD COLUMN IF NOT EXISTS sede_id uuid;
ALTER TABLE public.campeonato ADD COLUMN IF NOT EXISTS bases text;
ALTER TABLE public.campeonato ADD COLUMN IF NOT EXISTS creado_por character varying;
ALTER TABLE public.campeonato ADD COLUMN IF NOT EXISTS sorteado_en timestamp with time zone;
ALTER TABLE public.campeonato ADD COLUMN IF NOT EXISTS campeon_academia_id uuid;

-- El estado ahora admite INSCRIPCION (se quita el CHECK anterior, tenga el nombre que tenga)
DO $$
DECLARE
  c record;
BEGIN
  FOR c IN
    SELECT conname FROM pg_constraint
    WHERE conrelid = 'public.campeonato'::regclass
      AND contype = 'c'
      AND pg_get_constraintdef(oid) LIKE '%PROGRAMADO%'
  LOOP
    EXECUTE format('ALTER TABLE public.campeonato DROP CONSTRAINT %I', c.conname);
  END LOOP;
END $$;

ALTER TABLE public.campeonato ADD CONSTRAINT campeonato_estado_check
  CHECK (estado::text = ANY (ARRAY['PROGRAMADO', 'INSCRIPCION', 'EN_CURSO', 'FINALIZADO', 'CANCELADO']));

ALTER TABLE public.campeonato DROP CONSTRAINT IF EXISTS campeonato_cupos_check;
ALTER TABLE public.campeonato ADD CONSTRAINT campeonato_cupos_check
  CHECK (cupos IS NULL OR cupos IN (4, 8, 16));

ALTER TABLE public.campeonato DROP CONSTRAINT IF EXISTS campeonato_academia_organizadora_id_fkey;
ALTER TABLE public.campeonato ADD CONSTRAINT campeonato_academia_organizadora_id_fkey
  FOREIGN KEY (academia_organizadora_id) REFERENCES public.academias(id);

ALTER TABLE public.campeonato DROP CONSTRAINT IF EXISTS campeonato_sede_id_fkey;
ALTER TABLE public.campeonato ADD CONSTRAINT campeonato_sede_id_fkey
  FOREIGN KEY (sede_id) REFERENCES public.sedes(id);

ALTER TABLE public.campeonato DROP CONSTRAINT IF EXISTS campeonato_creado_por_fkey;
ALTER TABLE public.campeonato ADD CONSTRAINT campeonato_creado_por_fkey
  FOREIGN KEY (creado_por) REFERENCES public.usuarios(id);

ALTER TABLE public.campeonato DROP CONSTRAINT IF EXISTS campeonato_campeon_academia_id_fkey;
ALTER TABLE public.campeonato ADD CONSTRAINT campeonato_campeon_academia_id_fkey
  FOREIGN KEY (campeon_academia_id) REFERENCES public.academias(id);

-- ---------------------------------------------------------------------
-- 2. Clubes inscritos (se inscribe el club, no un equipo)
-- ---------------------------------------------------------------------
CREATE SEQUENCE IF NOT EXISTS public.pago_operacion_seq START 100001;

CREATE TABLE IF NOT EXISTS public.campeonato_club (
  id uuid NOT NULL DEFAULT gen_random_uuid(),
  campeonato_id bigint NOT NULL,
  academia_id uuid NOT NULL,
  inscrito_por character varying,
  fecha_inscripcion timestamp with time zone NOT NULL DEFAULT now(),
  numero_cupo smallint NOT NULL,                            -- 1..cupos, en orden de inscripción
  monto_pagado numeric(10,2) NOT NULL DEFAULT 0,
  metodo_pago character varying,
  numero_operacion character varying DEFAULT ('SIM-'::text || nextval('public.pago_operacion_seq'::regclass)),   -- la app envía null para el organizador (no paga)
  estado character varying NOT NULL DEFAULT 'INSCRITO'::character varying,
  equipo_campeonato_id uuid,                                -- equipo que representa al club; vacío = sin equipo confirmado
  CONSTRAINT campeonato_club_pkey PRIMARY KEY (id),
  CONSTRAINT campeonato_club_campeonato_id_fkey FOREIGN KEY (campeonato_id) REFERENCES public.campeonato(id),
  CONSTRAINT campeonato_club_academia_id_fkey FOREIGN KEY (academia_id) REFERENCES public.academias(id),
  CONSTRAINT campeonato_club_inscrito_por_fkey FOREIGN KEY (inscrito_por) REFERENCES public.usuarios(id),
  CONSTRAINT campeonato_club_equipo_campeonato_id_fkey FOREIGN KEY (equipo_campeonato_id) REFERENCES public.equipos(id),
  CONSTRAINT campeonato_club_campeonato_academia_key UNIQUE (campeonato_id, academia_id),   -- un club se inscribe una sola vez
  CONSTRAINT campeonato_club_numero_cupo_key UNIQUE (campeonato_id, numero_cupo),           -- dos clubes a la vez no toman el mismo cupo
  CONSTRAINT campeonato_club_numero_cupo_check CHECK (numero_cupo BETWEEN 1 AND 16),
  CONSTRAINT campeonato_club_numero_operacion_key UNIQUE (numero_operacion),
  CONSTRAINT campeonato_club_estado_check CHECK (estado::text = ANY (ARRAY['INSCRITO', 'EQUIPO_CONFIRMADO', 'SIN_EQUIPO'])),
  CONSTRAINT campeonato_club_monto_check CHECK (monto_pagado >= 0)
);

CREATE INDEX IF NOT EXISTS campeonato_club_academia_idx ON public.campeonato_club (academia_id);

-- ---------------------------------------------------------------------
-- 3. Llave de la eliminatoria (un cruce por fila, por club)
--    El ganador de (ronda, posicion) pasa a (ronda + 1, posicion / 2 redondeado hacia arriba):
--    posición impar -> lado A, posición par -> lado B.
--    Un W.O. o un pase directo se resuelve en esta tabla, sin crear partido.
--    La posición única impide que un segundo sorteo cree la llave otra vez.
-- ---------------------------------------------------------------------
CREATE TABLE IF NOT EXISTS public.campeonato_llave (
  id uuid NOT NULL DEFAULT gen_random_uuid(),
  campeonato_id bigint NOT NULL,
  fase_id bigint NOT NULL,
  ronda smallint NOT NULL,                                  -- 1 = primera ronda
  posicion smallint NOT NULL,                               -- 1..n dentro de la ronda
  academia_a_id uuid,
  academia_b_id uuid,
  partido_id bigint,                                        -- se crea al iniciar el partido
  iniciado_en timestamp with time zone,                     -- inicio del reloj simulado
  goles_a smallint,                                         -- marcador congelado al cierre
  goles_b smallint,
  ganador_academia_id uuid,
  estado character varying NOT NULL DEFAULT 'PENDIENTE'::character varying,
  definicion character varying,                             -- cómo se resolvió el cruce
  CONSTRAINT campeonato_llave_pkey PRIMARY KEY (id),
  CONSTRAINT campeonato_llave_campeonato_id_fkey FOREIGN KEY (campeonato_id) REFERENCES public.campeonato(id),
  CONSTRAINT campeonato_llave_fase_id_fkey FOREIGN KEY (fase_id) REFERENCES public.fase_campeonato(id),
  CONSTRAINT campeonato_llave_academia_a_id_fkey FOREIGN KEY (academia_a_id) REFERENCES public.academias(id),
  CONSTRAINT campeonato_llave_academia_b_id_fkey FOREIGN KEY (academia_b_id) REFERENCES public.academias(id),
  CONSTRAINT campeonato_llave_ganador_academia_id_fkey FOREIGN KEY (ganador_academia_id) REFERENCES public.academias(id),
  CONSTRAINT campeonato_llave_partido_id_fkey FOREIGN KEY (partido_id) REFERENCES public.partido(id),
  CONSTRAINT campeonato_llave_posicion_key UNIQUE (campeonato_id, ronda, posicion),
  CONSTRAINT campeonato_llave_partido_id_key UNIQUE (partido_id),
  CONSTRAINT campeonato_llave_estado_check CHECK (estado::text = ANY (ARRAY['PENDIENTE', 'EN_JUEGO', 'POR_PENALES', 'FINALIZADO'])),
  CONSTRAINT campeonato_llave_definicion_check CHECK (definicion IS NULL OR definicion::text = ANY (ARRAY['JUGADO', 'PENALES', 'WO', 'PASE_DIRECTO']))
);

-- ---------------------------------------------------------------------
-- 4. Acceso: igual que el resto de tablas (la app usa Firebase Auth y la
--    llave pública de Supabase, los permisos por rol se validan en la app)
-- ---------------------------------------------------------------------
ALTER TABLE public.campeonato_club DISABLE ROW LEVEL SECURITY;
ALTER TABLE public.campeonato_llave DISABLE ROW LEVEL SECURITY;

COMMIT;

-- Para que la API de Supabase reconozca de inmediato las columnas y tablas nuevas
NOTIFY pgrst, 'reload schema';
