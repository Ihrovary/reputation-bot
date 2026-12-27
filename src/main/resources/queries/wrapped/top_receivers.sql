WITH
    votes
        AS (
        SELECT
            receiver_id,
            received >= :year_start            AS in_year,
            count(1) FILTER (WHERE amount > 0) AS upvotes,
            count(1) FILTER (WHERE amount < 0) AS downvotes
        FROM
            reputation_log
        WHERE guild_id = :guild_id
          AND received >= :previous_year_start
          AND received < :year_end
          AND receiver_id NOT IN (
            SELECT user_id
            FROM cleanup_schedule
            WHERE guild_id = :guild_id
              AND user_id IS NOT NULL
                                 )
        GROUP BY receiver_id, in_year
           ),
    ranked
        AS (
        -- Years are ranked independently to find out who was not part of the top in the previous year.
        SELECT
            receiver_id,
            in_year,
            upvotes,
            downvotes,
            row_number() OVER (PARTITION BY in_year ORDER BY upvotes DESC, downvotes, receiver_id) AS rank
        FROM
            votes
        WHERE upvotes > 0
           )
SELECT
    r.rank,
    r.receiver_id                                                                AS user_id,
    r.upvotes,
    r.downvotes,
    -- The current reputation is independent of the selected year.
    (coalesce((
                  SELECT sum(l.amount)
                  FROM reputation_log l
                  WHERE l.guild_id = :guild_id
                    AND l.receiver_id = r.receiver_id
                    AND (l.received > :reset_date OR :reset_date::TIMESTAMP IS NULL)
              ), 0)
        + coalesce((
                       SELECT sum(o.amount)
                       FROM reputation_offset o
                       WHERE o.guild_id = :guild_id
                         AND o.user_id = r.receiver_id
                         AND (o.added > :reset_date OR :reset_date::TIMESTAMP IS NULL)
                   ), 0))::BIGINT                                                AS reputation,
    -- Without any data for the previous year everyone would be a newcomer, which is meaningless.
    EXISTS (SELECT 1 FROM ranked p WHERE NOT p.in_year)
        AND NOT EXISTS (
        SELECT 1
        FROM ranked p
        WHERE NOT p.in_year
          AND p.rank <= :limit
          AND p.receiver_id = r.receiver_id
                       )                                                         AS newcomer
FROM
    ranked r
WHERE r.in_year
  AND r.rank <= :limit
ORDER BY r.rank;
