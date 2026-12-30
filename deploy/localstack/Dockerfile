# Plays the EC2 server: Amazon Linux 2023 with systemd, the same system as on AWS. LocalStack's free plan
# only pretends to start servers. Docker is not installed here: that is the job of our own setup script.
FROM amazonlinux:2023
RUN dnf install -y -q systemd awscli-2 util-linux procps-ng iptables-nft tar gzip \
 && systemctl mask systemd-udevd.service systemd-udevd-control.socket systemd-udevd-kernel.socket \
      systemd-networkd-wait-online.service console-getty.service getty.target
# Only downloaded, not installed: the setup script then needs seconds instead of minutes in every test.
RUN dnf install -y -q --downloadonly docker
# The server talks to LocalStack instead of AWS, and to a registry on this computer without HTTPS.
RUN mkdir -p /root/.aws /etc/docker \
 && printf '[default]\nendpoint_url = http://host.docker.internal:4566\naws_access_key_id = test\naws_secret_access_key = test\n' > /root/.aws/config \
 && echo '{"insecure-registries": ["registry:5000"]}' > /etc/docker/daemon.json
STOPSIGNAL SIGRTMIN+3
CMD ["/usr/lib/systemd/systemd"]
