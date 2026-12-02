create table app_user (
    user_id bigint primary key auto_increment,
    username varchar(100) unique not null,
    password_hash varchar(60) not null,
    role varchar(20) not null,
    customer_id bigint unique,
    branch_id bigint,
    must_change_password boolean not null default true,
    created_at timestamp default current_timestamp not null,
    constraint chk_app_user_role check (role in ('ADMIN', 'BRANCH_MANAGER', 'CUSTOMER')),
    constraint chk_app_user_scope check (
        (role = 'ADMIN' and customer_id is null and branch_id is null)
            or (role = 'BRANCH_MANAGER' and branch_id is not null and customer_id is null)
            or (role = 'CUSTOMER' and customer_id is not null and branch_id is null)),
    constraint fk_app_user_customer foreign key (customer_id) references customer (customer_id),
    constraint fk_app_user_branch foreign key (branch_id) references branch (branch_id)
);