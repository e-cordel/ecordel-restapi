CREATE TABLE public.password_reset (
    id uuid PRIMARY KEY,
    user_id bigint NOT NULL UNIQUE REFERENCES public.cordel_user (id),
    token_hash character varying(64) NOT NULL UNIQUE,
    expires_at timestamp with time zone NOT NULL,
    consumed_at timestamp with time zone
);
