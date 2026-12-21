DROP TABLE public.password_reset;
DROP TABLE public.email_verification;

CREATE TABLE public.user_verification (
    id uuid PRIMARY KEY,
    user_id bigint NOT NULL REFERENCES public.cordel_user (id),
    type character varying(32) NOT NULL,
    token_hash character varying(64) NOT NULL UNIQUE,
    expires_at timestamp with time zone NOT NULL,
    consumed_at timestamp with time zone,
    UNIQUE (user_id, type)
);
