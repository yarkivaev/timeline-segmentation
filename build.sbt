name := "timeline-segmentation"
organization := "io.yarkivaev"
version := "0.1.0"
scalaVersion := "3.5.2"
licenses := Seq("MIT" -> url("https://opensource.org/license/mit"))
homepage := Some(url("https://github.com/yarkivaev/timeline-segmentation"))
Compile / packageBin / mappings += baseDirectory.value / "LICENSE" -> "META-INF/LICENSE"
libraryDependencies += "org.scalameta" %% "munit" % "1.0.0" % Test
