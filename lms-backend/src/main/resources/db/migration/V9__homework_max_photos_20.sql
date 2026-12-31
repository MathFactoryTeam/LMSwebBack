-- 숙제 하나에 올릴 수 있는 사진 최대 장수를 10장에서 20장으로 늘린다
ALTER TABLE homework DROP CONSTRAINT ck_homework_max_photos;
ALTER TABLE homework ADD CONSTRAINT ck_homework_max_photos CHECK (max_photos BETWEEN 1 AND 20);
