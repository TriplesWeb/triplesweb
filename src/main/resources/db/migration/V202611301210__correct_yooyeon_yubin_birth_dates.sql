-- 김유연·공유빈 생년월일. 신규 시드의 DataInitializer와 같은 값이며, 이미 같은 값이면 그대로 둔다.
UPDATE artist
SET birth_date = '2001-02-09'
WHERE eng_name = 'yooyeon'
  AND (birth_date IS NULL OR birth_date <> '2001-02-09');

UPDATE artist
SET birth_date = '2005-02-03'
WHERE eng_name = 'yubin'
  AND (birth_date IS NULL OR birth_date <> '2005-02-03');
