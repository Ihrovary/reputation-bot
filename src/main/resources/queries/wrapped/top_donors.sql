SELECT
    row_number() OVER (ORDER BY count(1) DESC, donor_id) AS rank,
    donor_id                                             AS user_id,
    count(1)                                             AS upvotes
FROM
    reputation_log
WHERE guild_id = :guild_id
  AND received >= :year_start
  AND received < :year_end
  AND amount > 0
  AND donor_id IS NOT NULL
  AND donor_id NOT IN (
    SELECT user_id
    FROM cleanup_schedule
    WHERE guild_id = :guild_id
      AND user_id IS NOT NULL
                      )
GROUP BY donor_id
ORDER BY rank
LIMIT :limit;
