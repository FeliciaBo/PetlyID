// "Scan the tag" on the Add a pet page: opens the phone's back camera in the page (at once for
// owners), reads the QR code on the tag and sends its code to the normal form, so the owner
// doesn't have to type it.
// Admins also get a typed-code field as the fallback (no camera, camera blocked, or a worn tag).
// Owners only scan: the page tells them to use the phone's camera app if this doesn't work.
// Uses the browser's built-in BarcodeDetector where there is one (Chrome on Android),
// otherwise jsQR (js/jsQR.js, served from our own server). Camera access needs HTTPS (or localhost).
(function () {
    var panel = document.getElementById('scan-panel');
    var openButton = document.getElementById('scan-open');
    if (!panel || !openButton || !navigator.mediaDevices || !navigator.mediaDevices.getUserMedia) {
        return; // no camera support: the button stays hidden, typing the code still works
    }
    var video = panel.querySelector('video');
    var status = document.getElementById('scan-status');
    var closeButton = document.getElementById('scan-close');
    var form = document.getElementById('add-pet-form');
    var input = form.querySelector('input[name=code]');
    var scannedField = form.querySelector('input[name=scanned]');
    var orLine = document.getElementById('scan-or');
    var continueButton = document.getElementById('add-pet-continue');
    var unavailable = document.getElementById('scan-unavailable');
    var canvas = document.createElement('canvas');
    var context = canvas.getContext('2d', { willReadFrequently: true });
    var detector = null;
    var stream = null;
    var running = false;

    openButton.hidden = false;
    if (unavailable) unavailable.hidden = true;
    if (orLine) orLine.hidden = false;
    // Pink is for the one main action: with the camera on offer, that is scanning.
    if (continueButton) continueButton.classList.add('secondary');

    // A Petly tag's QR holds https://petlyid.github.io/t/CODE (or the app's own /t/CODE).
    // Returns the code, or null for any other QR code.
    function codeFrom(text) {
        var match = /\/t\/([A-Za-z0-9]{8})\/?(?:[?#].*)?$/.exec(text.trim());
        if (match) return match[1].toUpperCase();
        return null;
    }

    function say(key) {
        status.textContent = status.dataset[key];
    }

    function stop() {
        running = false;
        if (stream) stream.getTracks().forEach(function (t) { t.stop(); });
        stream = null;
        video.srcObject = null;
        panel.hidden = true;
        openButton.hidden = false;
    }

    function found(code) {
        stop();
        input.value = code;
        scannedField.value = '1';
        say('found');
        form.submit(); // the server checks the code like a typed one
    }

    function readFrame() {
        if (!running) return Promise.resolve(null);
        if (detector) {
            return detector.detect(video).then(function (codes) {
                return codes.map(function (c) { return c.rawValue; });
            });
        }
        var w = video.videoWidth, h = video.videoHeight;
        if (!w || !h) return Promise.resolve([]);
        var scale = Math.min(1, 640 / Math.max(w, h)); // smaller frames decode faster
        canvas.width = Math.round(w * scale);
        canvas.height = Math.round(h * scale);
        context.drawImage(video, 0, 0, canvas.width, canvas.height);
        var image = context.getImageData(0, 0, canvas.width, canvas.height);
        var result = window.jsQR(image.data, image.width, image.height, { inversionAttempts: 'dontInvert' });
        return Promise.resolve(result ? [result.data] : []);
    }

    function loop() {
        if (!running) return;
        readFrame().then(function (texts) {
            if (!running || !texts) return;
            for (var i = 0; i < texts.length; i++) {
                var code = codeFrom(texts[i]);
                if (code) { found(code); return; }
            }
            if (texts.length) say('notPetly'); // a QR code, but not one of ours
            setTimeout(loop, detector ? 150 : 100);
        }).catch(function () {
            setTimeout(loop, 300);
        });
    }

    function start() {
        openButton.hidden = true;
        panel.hidden = false;
        say('starting');
        var setup = Promise.resolve();
        if ('BarcodeDetector' in window && !detector) {
            setup = window.BarcodeDetector.getSupportedFormats().then(function (formats) {
                if (formats.indexOf('qr_code') >= 0) detector = new window.BarcodeDetector({ formats: ['qr_code'] });
            }).catch(function () { /* use jsQR */ });
        }
        setup.then(function () {
            return navigator.mediaDevices.getUserMedia({
                video: { facingMode: { ideal: 'environment' } }, audio: false
            });
        }).then(function (s) {
            stream = s;
            video.srcObject = s;
            return video.play();
        }).then(function () {
            say('aim');
            running = true;
            panel.scrollIntoView({ block: 'nearest', behavior: 'smooth' });
            loop();
        }).catch(function (e) {
            stop();
            openButton.hidden = true; // don't offer it again; point to the code field instead
            document.getElementById('scan-error').hidden = false;
            document.getElementById('scan-error').textContent =
                (e && e.name === 'NotAllowedError') ? status.dataset.denied : status.dataset.failed;
            if (input.type !== 'hidden') input.focus();
        });
    }

    openButton.addEventListener('click', start);
    // Owners came here to scan, so the camera opens without an extra tap. (Admins can also
    // type the code, so for them it waits for the button.) If the camera can't start, the
    // page says why, just as after a tap.
    if (openButton.dataset.autostart === 'true') start();
    closeButton.addEventListener('click', stop);
    // Leaving the page (or switching app) turns the camera off.
    document.addEventListener('visibilitychange', function () { if (document.hidden && running) stop(); });
    window.addEventListener('pagehide', stop);
})();
