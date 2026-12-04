DO $$
BEGIN
  IF NOT EXISTS (
    SELECT 1 FROM pg_publication_tables
    WHERE pubname = 'supabase_realtime'
      AND schemaname = 'public'
      AND tablename = 'partido'
  ) THEN
    ALTER PUBLICATION supabase_realtime ADD TABLE public.partido;
  END IF;

  IF NOT EXISTS (
    SELECT 1 FROM pg_publication_tables
    WHERE pubname = 'supabase_realtime'
      AND schemaname = 'public'
      AND tablename = 'partido_equipo'
  ) THEN
    ALTER PUBLICATION supabase_realtime ADD TABLE public.partido_equipo;
  END IF;

  IF NOT EXISTS (
    SELECT 1 FROM pg_publication_tables
    WHERE pubname = 'supabase_realtime'
      AND schemaname = 'public'
      AND tablename = 'eventos_partido'
  ) THEN
    ALTER PUBLICATION supabase_realtime ADD TABLE public.eventos_partido;
  END IF;
END;
$$;
