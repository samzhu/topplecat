plugins {
	java
	id("io.github.samzhu.topplecat") version "0.4.0"
}

dependencies {
	testImplementation("io.github.samzhu.topplecat:topplecat-junit:0.4.0")
	testImplementation("org.junit.jupiter:junit-jupiter:6.1.1")
	testRuntimeOnly("org.junit.platform:junit-platform-launcher:6.1.1")
}

tasks.test {
	useJUnitPlatform()
}
