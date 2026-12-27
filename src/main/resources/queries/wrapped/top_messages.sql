-- When someone says thanks in an answer, the referenced message is the one which was actually upvoted.
SELECT
    coalesce(nullif(ref_message_id, 0), message_id) AS target_message_id,
    channel_id,
    count(1)                                        AS upvotes
FROM
    reputation_log
WHERE guild_id = :guild_id
  AND received >= :year_start
  AND received < :year_end
  AND channel_id != 0
  AND amount > 0
GROUP BY target_message_id, channel_id
ORDER BY upvotes DESC, target_message_id
LIMIT :limit;
