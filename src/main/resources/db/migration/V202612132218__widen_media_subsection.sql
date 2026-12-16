-- 저장된 탭·속탭 값은 그대로 두고, 칸만 늘린다.
ALTER TABLE media MODIFY COLUMN subsection VARCHAR(255) NULL;
