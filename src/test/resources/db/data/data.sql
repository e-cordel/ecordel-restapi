insert into author (name, about, email)
values ('Author 1', 'About Author 1', 'author1@ecordel.com');

insert into author (name, about, email)
values ('Author 2', 'About Author 2', 'author2@ecordel.com');

insert into author (name, about, email)
values ('Author 3', 'About Author 3', 'author3@ecordel.com');

insert into cordel (title, author_id, content, xilogravura_url, description)
values ('Title 01', 1, 'Lorem ipsum dolor sit amet, consectetur adipiscing elit. Sed turpis nisi, mollis vitae odio ac, dignissim gravida nunc. Nam ac bibendum lectus. Nulla id fermentum eros, sed ornare risus. Pellentesque faucibus dui et luctus efficitur.', 'https://i.pinimg.com/originals/25/9d/47/259d47304bf26a4678cb039b8d8ce7f9.jpg', 'Cordel descrition');
insert into cordel_tags (cordel_id, tags) values (1,'tag1');
insert into cordel_tags (cordel_id, tags) values (1,'tag2');
insert into cordel_tags (cordel_id, tags) values (1,'tag3');

insert into cordel (title, author_id, content, xilogravura_url, description)
values ('Title 01', 2, 'Lorem ipsum dolor sit amet, consectetur adipiscing elit. Sed turpis nisi, mollis vitae odio ac, dignissim gravida nunc. Nam ac bibendum lectus. Nulla id fermentum eros, sed ornare risus. Pellentesque faucibus dui et luctus efficitur.', 'https://i.pinimg.com/originals/25/9d/47/259d47304bf26a4678cb039b8d8ce7f9.jpg', 'Cordel descrition');
insert into cordel_tags (cordel_id, tags) values (2,'tag1');
insert into cordel_tags (cordel_id, tags) values (2,'tag2');
insert into cordel_tags (cordel_id, tags) values (2,'tag3');

insert into cordel (title, author_id, content, xilogravura_url, description)
values ('Title 03', 3, 'Lorem ipsum dolor sit amet, consectetur adipiscing elit. Sed turpis nisi, mollis vitae odio ac, dignissim gravida nunc. Nam ac bibendum lectus. Nulla id fermentum eros, sed ornare risus. Pellentesque faucibus dui et luctus efficitur.', 'https://i.pinimg.com/originals/25/9d/47/259d47304bf26a4678cb039b8d8ce7f9.jpg', 'Cordel descrition');

insert into cordel (title, author_id, content, xilogravura_url, description)
values ('Title 04', 1, 'Lorem ipsum dolor sit amet, consectetur adipiscing elit. Sed turpis nisi, mollis vitae odio ac, dignissim gravida nunc. Nam ac bibendum lectus. Nulla id fermentum eros, sed ornare risus. Pellentesque faucibus dui et luctus efficitur.', 'https://i.pinimg.com/originals/25/9d/47/259d47304bf26a4678cb039b8d8ce7f9.jpg', 'Cordel descrition');

insert into cordel (title, author_id, content, xilogravura_url, description)
values ('Title 05', 2, 'Lorem ipsum dolor sit amet, consectetur adipiscing elit. Sed turpis nisi, mollis vitae odio ac, dignissim gravida nunc. Nam ac bibendum lectus. Nulla id fermentum eros, sed ornare risus. Pellentesque faucibus dui et luctus efficitur.', 'https://i.pinimg.com/originals/25/9d/47/259d47304bf26a4678cb039b8d8ce7f9.jpg', 'Cordel descrition');

insert into cordel (title, author_id, content, xilogravura_url, description)
values ('Title 06', 3, 'Lorem ipsum dolor sit amet, consectetur adipiscing elit. Sed turpis nisi, mollis vitae odio ac, dignissim gravida nunc. Nam ac bibendum lectus. Nulla id fermentum eros, sed ornare risus. Pellentesque faucibus dui et luctus efficitur.', 'https://i.pinimg.com/originals/25/9d/47/259d47304bf26a4678cb039b8d8ce7f9.jpg', 'Cordel descrition');

insert into cordel (title, author_id, content, xilogravura_url, description)
values ('Title 07', 1, 'Lorem ipsum dolor sit amet, consectetur adipiscing elit. Sed turpis nisi, mollis vitae odio ac, dignissim gravida nunc. Nam ac bibendum lectus. Nulla id fermentum eros, sed ornare risus. Pellentesque faucibus dui et luctus efficitur.', 'https://i.pinimg.com/originals/25/9d/47/259d47304bf26a4678cb039b8d8ce7f9.jpg', 'Cordel descrition');

insert into cordel (title, author_id, content, xilogravura_url, description)
values ('Title 08', 2, 'Lorem ipsum dolor sit amet, consectetur adipiscing elit. Sed turpis nisi, mollis vitae odio ac, dignissim gravida nunc. Nam ac bibendum lectus. Nulla id fermentum eros, sed ornare risus. Pellentesque faucibus dui et luctus efficitur.', 'https://i.pinimg.com/originals/25/9d/47/259d47304bf26a4678cb039b8d8ce7f9.jpg', 'Cordel descrition');

insert into cordel (title, author_id, content, xilogravura_url, description)
values ('Title 09', 3, 'Lorem ipsum dolor sit amet, consectetur adipiscing elit. Sed turpis nisi, mollis vitae odio ac, dignissim gravida nunc. Nam ac bibendum lectus. Nulla id fermentum eros, sed ornare risus. Pellentesque faucibus dui et luctus efficitur.', 'https://i.pinimg.com/originals/25/9d/47/259d47304bf26a4678cb039b8d8ce7f9.jpg', 'Cordel descrition');

insert into cordel (title, author_id, content, xilogravura_url, description)
values ('Title 10', 1, 'Lorem ipsum dolor sit amet, consectetur adipiscing elit. Sed turpis nisi, mollis vitae odio ac, dignissim gravida nunc. Nam ac bibendum lectus. Nulla id fermentum eros, sed ornare risus. Pellentesque faucibus dui et luctus efficitur.', 'https://i.pinimg.com/originals/25/9d/47/259d47304bf26a4678cb039b8d8ce7f9.jpg', 'Cordel descrition');

insert into cordel_authority(authority)
select 'ADMIN'
where not exists (select 1 from cordel_authority where authority = 'ADMIN');
insert into cordel_authority(authority)
select 'USER'
where not exists (select 1 from cordel_authority where authority = 'USER');
insert into cordel_authority(authority)
select 'AUTHOR'
where not exists (select 1 from cordel_authority where authority = 'AUTHOR');
insert into cordel_authority(authority)
select 'EDITOR'
where not exists (select 1 from cordel_authority where authority = 'EDITOR');

insert into cordel_user (username, password, enabled, name)
values ('admin','$2a$10$a1U/XuTEv1zrHOKStAEO6OUrIvVvQJLrLOUffqzCuD1Z6Thac1yBC',true,'Administrator');

insert into user_authority (user_id, authority_id)
select u.id, a.id
from cordel_user u, cordel_authority a
where u.username = 'admin'
  and a.authority = 'ADMIN'
  and not exists (
      select 1
      from user_authority ua
      where ua.user_id = u.id and ua.authority_id = a.id
  );