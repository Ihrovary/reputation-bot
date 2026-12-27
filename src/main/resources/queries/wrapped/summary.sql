-- One row per month with activity plus one row without a month, containing the totals of the whole year.
SELECT
    extract(MONTH FROM received::TIMESTAMPTZ AT TIME ZONE 'UTC')::INTEGER AS month,
    count(1) FILTER (WHERE amount > 0)                                    AS upvotes,
    count(1) FILTER (WHERE amount < 0)                                    AS downvotes,
    count(DISTINCT donor_id)                                              AS donors,
    count(DISTINCT receiver_id)                                           AS receivers
FROM
    reputation_log
WHERE guild_id = :guild_id
  AND received >= :year_start
  AND received < :year_end
GROUP BY GROUPING SETS ((1), ())
ORDER BY month NULLS FIRST;
