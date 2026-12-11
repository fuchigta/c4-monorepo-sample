# apps/api のビルド環境（souther-trial の scripts/env.sh を流用）。使う前に `. scripts/env.sh`。
export JAVA_HOME="$HOME/.local/jdk-25"
export PATH="$JAVA_HOME/bin:$HOME/.local/souther-0.5.0/bin:$HOME/.local/maven-3.9.16/bin:$PATH"
# Egress here: TLS is intercepted by a sandbox CA, and the egress proxy is reachable only over IPv6
# (its IPv4 address answers with a policy denial). Maven's JVM needs the CA in its trust store and must
# prefer IPv6 for the proxy name.
export MAVEN_OPTS="-Djavax.net.ssl.trustStore=$HOME/workspace/work/java-truststore.p12 -Djavax.net.ssl.trustStorePassword=changeit -Djava.net.preferIPv6Addresses=true"
# The JVM's user.home is /root here (HOME is /home/hatch), so point Maven at ~/.m2 explicitly.
export MAVEN_ARGS="-s $HOME/.m2/settings.xml -Dmaven.repo.local=$HOME/.m2/repository"
# Without a locale the JVM writes stdout as ASCII and the souther report's punctuation turns into '?'.
export LANG=C.UTF-8
