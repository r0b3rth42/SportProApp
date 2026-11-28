BEGIN;

CREATE TABLE IF NOT EXISTS public.eventos_partido_auditoria (
  id uuid PRIMARY KEY DEFAULT gen_random_uuid(),
  partido_id bigint NOT NULL REFERENCES public.partido(id) ON DELETE CASCADE,
  evento_id uuid NOT NULL,
  accion varchar(20) NOT NULL CHECK (accion IN ('REGISTRADO', 'EDITADO', 'ELIMINADO')),
  descripcion text NOT NULL,
  actor_id varchar(128),
  created_at timestamptz NOT NULL DEFAULT now()
);

CREATE INDEX IF NOT EXISTS eventos_partido_auditoria_partido_idx
  ON public.eventos_partido_auditoria (partido_id, created_at DESC);

ALTER TABLE public.eventos_partido_auditoria DISABLE ROW LEVEL SECURITY;

CREATE OR REPLACE FUNCTION public.fn_sync_partido_evento_goles()
RETURNS trigger AS $$
BEGIN
  IF TG_OP = 'INSERT' THEN
    IF NEW.tipo_evento = 'GOL' THEN
      UPDATE public.partido_equipo
      SET goles = COALESCE(goles, 0) + 1
      WHERE partido_id = NEW.partido_id AND equipo_id = NEW.equipo_id;
    END IF;
    RETURN NEW;
  ELSIF TG_OP = 'DELETE' THEN
    IF OLD.tipo_evento = 'GOL' THEN
      UPDATE public.partido_equipo
      SET goles = GREATEST(COALESCE(goles, 0) - 1, 0)
      WHERE partido_id = OLD.partido_id AND equipo_id = OLD.equipo_id;
    END IF;
    RETURN OLD;
  END IF;

  IF OLD.tipo_evento = 'GOL'
     AND (NEW.tipo_evento <> 'GOL'
          OR NEW.partido_id <> OLD.partido_id
          OR NEW.equipo_id <> OLD.equipo_id) THEN
    UPDATE public.partido_equipo
    SET goles = GREATEST(COALESCE(goles, 0) - 1, 0)
    WHERE partido_id = OLD.partido_id AND equipo_id = OLD.equipo_id;
  END IF;

  IF NEW.tipo_evento = 'GOL'
     AND (OLD.tipo_evento <> 'GOL'
          OR NEW.partido_id <> OLD.partido_id
          OR NEW.equipo_id <> OLD.equipo_id) THEN
    UPDATE public.partido_equipo
    SET goles = COALESCE(goles, 0) + 1
    WHERE partido_id = NEW.partido_id AND equipo_id = NEW.equipo_id;
  END IF;

  RETURN NEW;
END;
$$ LANGUAGE plpgsql;

DROP TRIGGER IF EXISTS tr_sync_partido_evento_goles ON public.eventos_partido;
CREATE TRIGGER tr_sync_partido_evento_goles
AFTER INSERT OR UPDATE OR DELETE
ON public.eventos_partido
FOR EACH ROW
EXECUTE FUNCTION public.fn_sync_partido_evento_goles();

CREATE OR REPLACE FUNCTION public.fn_auditar_evento_partido()
RETURNS trigger AS $$
DECLARE
  v_accion varchar(20);
  v_partido_id bigint;
  v_evento_id uuid;
  v_descripcion text;
  v_actor_id varchar(128);
BEGIN
  v_actor_id := NULLIF(current_setting('request.jwt.claim.sub', true), '');

  IF TG_OP = 'INSERT' THEN
    v_accion := 'REGISTRADO';
    v_partido_id := NEW.partido_id;
    v_evento_id := NEW.id;
    v_descripcion := format('Evento %s registrado en el minuto %s.', NEW.tipo_evento, NEW.minuto);
  ELSIF TG_OP = 'UPDATE' THEN
    v_accion := 'EDITADO';
    v_partido_id := NEW.partido_id;
    v_evento_id := NEW.id;
    v_descripcion := format(
      'Evento %s corregido: minuto %s → %s.',
      NEW.tipo_evento,
      OLD.minuto,
      NEW.minuto
    );
  ELSE
    v_accion := 'ELIMINADO';
    v_partido_id := OLD.partido_id;
    v_evento_id := OLD.id;
    v_descripcion := format('Evento %s eliminado del minuto %s.', OLD.tipo_evento, OLD.minuto);
  END IF;

  INSERT INTO public.eventos_partido_auditoria (
    partido_id, evento_id, accion, descripcion, actor_id
  ) VALUES (
    v_partido_id, v_evento_id, v_accion, v_descripcion, v_actor_id
  );

  RETURN NULL;
END;
$$ LANGUAGE plpgsql;

DROP TRIGGER IF EXISTS tr_auditar_evento_partido ON public.eventos_partido;
CREATE TRIGGER tr_auditar_evento_partido
AFTER INSERT OR UPDATE OR DELETE
ON public.eventos_partido
FOR EACH ROW
EXECUTE FUNCTION public.fn_auditar_evento_partido();

COMMIT;
