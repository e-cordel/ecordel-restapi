insert into cordel_authority(authority)
select 'ADMIN'
where not exists (select 1 from cordel_authority where authority = 'ADMIN');
insert into cordel_authority(authority)
select 'USER'
where not exists (select 1 from cordel_authority where authority = 'USER');

insert into cordel_user (username, password, enabled, name)
values ('admin','$2a$10$a1U/XuTEv1zrHOKStAEO6OUrIvVvQJLrLOUffqzCuD1Z6Thac1yBC',true,'Administrator');
insert into user_authority (user_id, authority_id) values (
    (select id from cordel_user where username = 'admin'),
    (select id from cordel_authority where authority='ADMIN')
);

insert into cordel_user (username, password, enabled, name)
values ('user','$2a$10$le/bZVK3PGj6C2aUW79vwepOYr9msThczEP8KCEengZI7OrYtRbLi',true,'User');
insert into user_authority (user_id, authority_id) values (
    (select id from cordel_user where username = 'user'),
    (select id from cordel_authority where authority='USER')
);
