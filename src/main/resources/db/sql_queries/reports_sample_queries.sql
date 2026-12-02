-- Counting rules
-- 1. Only SUCCESS transactions count toward volume and daily amounts.
-- 2. In per-account reports a transfer counts once for each of its two accounts.
-- 3. In daily amounts a transfer counts once, by its amount.
-- 4. A day is the MySQL session's local date.
-- 5. A history lists each transaction once, newest first, with the failure reason when there is one.
-- 6. The failure report counts both failed_transaction and rejected_request.

-- Report 1: top 10 accounts by transaction volume
select x.account_number, count(*) as transactions, sum(x.amount) as total_amount
from (
         select source_account as account_number, amount from bank_transaction
         where status = 'SUCCESS' and source_account is not null
         union all
         select destination_account, amount from bank_transaction
         where status = 'SUCCESS' and destination_account is not null
     ) x
group by x.account_number
order by transactions desc, total_amount desc
limit 10;

-- Report 2: failed and rejected requests grouped by reason
select y.error_category, y.reason, count(*) as occurrences
from (
         select f.error_category, f.reason from failed_transaction f
         union all
         select r.error_category, r.reason from rejected_request r
     ) y
group by y.error_category, y.reason
order by occurrences desc;

-- Report 3: daily transaction amount by type
select date_format(created_at, '%Y-%m-%d') as `day`, type, count(*) as transactions, sum(amount) as total_amount
from bank_transaction
where status = 'SUCCESS'
group by date_format(created_at, '%Y-%m-%d'), type
order by `day` desc, type;

-- Report 4: accounts with more than N transactions (here N = 100): report 1 with a HAVING instead of LIMIT
select x.account_number, count(*) as transactions, sum(x.amount) as total_amount
from (
         select source_account as account_number, amount from bank_transaction
         where status = 'SUCCESS' and source_account is not null
         union all
         select destination_account, amount from bank_transaction
         where status = 'SUCCESS' and destination_account is not null
     ) x
group by x.account_number
having count(*) > 100
order by transactions desc;

-- Report 5: complete transaction history for a customer (here customer 2)
select t.transaction_id, t.created_at, t.type, t.channel, t.source_account, t.destination_account,
       t.amount, t.status, f.reason
from bank_transaction t
         left join failed_transaction f on f.transaction_id = t.transaction_id
where t.source_account in (select account_number from account where customer_id = 2)
   or t.destination_account in (select account_number from account where customer_id = 2)
order by t.created_at desc;

-- Report 6: complete transaction history for an account (here ACC1000002)
select t.transaction_id, t.created_at, t.type, t.channel, t.source_account, t.destination_account,
       t.amount, t.status, f.reason
from bank_transaction t
         left join failed_transaction f on f.transaction_id = t.transaction_id
where t.source_account = 'ACC1000002' or t.destination_account = 'ACC1000002'
order by t.created_at desc;