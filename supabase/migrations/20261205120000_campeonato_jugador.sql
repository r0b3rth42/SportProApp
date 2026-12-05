-- =====================================================================
-- Módulo 10 · Campeonatos (pantalla 10.15 Formar equipo del campeonato)
--
-- Crea:
--   * campeonato_jugador -> jugadores que cada club inscrito lleva al campeonato
--
-- El jugador sigue en su equipo de siempre: aquí solo se le vincula al campeonato.
-- La lógica (quién califica, mínimo de 11) está en la app, en CampeonatoRepository.
-- Se puede volver a ejecutar sin duplicar objetos.
-- =====================================================================

BEGIN;

CREATE TABLE IF NOT EXISTS public.campeonato_jugador (
  id uuid NOT NULL DEFAULT gen_random_uuid(),
  campeonato_id bigint NOT NULL,
  academia_id uuid NOT NULL,
  jugador_id character varying NOT NULL,
  agregado_en timestamp with time zone NOT NULL DEFAULT now(),
  CONSTRAINT campeonato_jugador_pkey PRIMARY KEY (id),
  CONSTRAINT campeonato_jugador_campeonato_id_fkey FOREIGN KEY (campeonato_id) REFERENCES public.campeonato(id),
  CONSTRAINT campeonato_jugador_academia_id_fkey FOREIGN KEY (academia_id) REFERENCES public.academias(id),
  CONSTRAINT campeonato_jugador_jugador_id_fkey FOREIGN KEY (jugador_id) REFERENCES public.jugadores(id),
  CONSTRAINT campeonato_jugador_campeonato_jugador_key UNIQUE (campeonato_id, jugador_id)   -- un jugador va una sola vez por campeonato
);

CREATE INDEX IF NOT EXISTS campeonato_jugador_club_idx ON public.campeonato_jugador (campeonato_id, academia_id);

ALTER TABLE public.campeonato_jugador DISABLE ROW LEVEL SECURITY;

COMMIT;

NOTIFY pgrst, 'reload schema';
