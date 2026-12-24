@echo off
setlocal
cd /d "%~dp0"
set "DB=aitutor-show-mysql-1"
docker exec "%DB%" sh -c "MYSQL_PWD=$MYSQL_PASSWORD mysql -u$MYSQL_USER ai_tutor -e 'SHOW COLUMNS FROM teacher_custom_course; SHOW COLUMNS FROM study_plan'" || goto failed
choice /C YN /M "Back up and update course_code and custom_course_id in aitutor-show-mysql-1"
if errorlevel 2 exit /b
if errorlevel 1 goto apply
exit /b
:apply
set "BACKUP=before-course-fix-%RANDOM%-%RANDOM%.sql"
if exist "%BACKUP%" goto failed
docker exec "%DB%" sh -c "MYSQL_PWD=$MYSQL_PASSWORD mysqldump -u$MYSQL_USER --single-transaction --no-tablespaces --set-gtid-purged=OFF ai_tutor" > "%BACKUP%" || goto failed
echo Backup saved to %BACKUP%
for %%F in (init\98-course-code.sql init\97-study-plan.sql init\99a-course-knowledge.sql init\99b-course-class.sql) do (
 docker exec -i "%DB%" sh -c "MYSQL_PWD=$MYSQL_PASSWORD mysql -u$MYSQL_USER ai_tutor" < "%%F" || goto failed
)
docker exec "%DB%" sh -c "MYSQL_PWD=$MYSQL_PASSWORD mysql -u$MYSQL_USER ai_tutor -e 'SELECT c.course_code FROM teacher_custom_course c LIMIT 0; SELECT custom_course_id FROM study_plan LIMIT 0; SELECT custom_course_id FROM class_info LIMIT 0; SELECT custom_course_id FROM chapter LIMIT 0; SELECT custom_course_id FROM knowledge_point LIMIT 0'" || goto failed
echo OK. Refresh the teacher and student pages.
pause
exit /b 0
:failed
echo Failed. Check the error above. Do not delete database volumes.
pause
exit /b 1
