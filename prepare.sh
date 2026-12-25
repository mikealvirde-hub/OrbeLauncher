set -e
M=app/src/main
mkdir -p $M/java $M/res/values $M/res/xml $M/res/drawable $M/res/mipmap-anydpi-v26
cp app.gradle app/build.gradle
cp AndroidManifest.xml $M/
cp *.kt $M/java/
cp styles.xml $M/res/values/
cp acc.xml $M/res/xml/
cp bg.xml orb.xml $M/res/drawable/
cp ic_launcher.xml $M/res/mipmap-anydpi-v26/
