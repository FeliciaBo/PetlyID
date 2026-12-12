// Shrinks a pet photo in the browser before it is uploaded, so a big phone photo (often 3–8 MB)
// fits the 1 MB upload limit and is sent quickly. The server still checks the size and makes its
// own small JPEG (PhotoProcessor), which also removes GPS and other camera data.
//
// petlyShrinkPhoto(file, maxBytes) resolves to:
//   - the original file when it is already small (under maxBytes and at most MAX_SIDE px),
//   - otherwise a new JPEG File, at most MAX_SIDE px on its longest side and under maxBytes,
//   - or the original file when the browser can't read it (the server then gives its message).
// Phones save photos sideways with a "rotate me" flag; browsers apply that flag when they draw
// the picture, so the shrunk JPEG comes out upright.
(function () {
    // The tag page shows the photo about 300 px wide and the server keeps at most 900 px,
    // so 1600 px leaves plenty of detail while keeping the file a few hundred KB.
    var MAX_SIDE = 1600;
    var MIN_SIDE = 400;
    var QUALITIES = [0.85, 0.75, 0.65, 0.55];

    function loadImage(file) {
        return new Promise(function (resolve, reject) {
            var url = URL.createObjectURL(file);
            var img = new Image();
            img.onload = function () { URL.revokeObjectURL(url); resolve(img); };
            img.onerror = function () { URL.revokeObjectURL(url); reject(new Error('unreadable')); };
            img.src = url;
        });
    }

    function toJpeg(img, side, quality) {
        var width = img.naturalWidth, height = img.naturalHeight;
        var scale = Math.min(1, side / Math.max(width, height));
        var canvas = document.createElement('canvas');
        canvas.width = Math.max(1, Math.round(width * scale));
        canvas.height = Math.max(1, Math.round(height * scale));
        var context = canvas.getContext('2d');
        context.fillStyle = '#fff'; // see-through parts of a PNG or GIF become white, not black
        context.fillRect(0, 0, canvas.width, canvas.height);
        context.imageSmoothingQuality = 'high';
        context.drawImage(img, 0, 0, canvas.width, canvas.height);
        return new Promise(function (resolve) { canvas.toBlob(resolve, 'image/jpeg', quality); });
    }

    function jpegName(name) {
        return (name || 'photo').replace(/\.[^.]*$/, '') + '.jpg';
    }

    window.petlyShrinkPhoto = function (file, maxBytes) {
        return loadImage(file).then(function (img) {
            if (file.size <= maxBytes && Math.max(img.naturalWidth, img.naturalHeight) <= MAX_SIDE) {
                return file;
            }
            var side = MAX_SIDE;
            var q = 0;
            function attempt() {
                return toJpeg(img, side, QUALITIES[q]).then(function (blob) {
                    if (!blob) return file; // the browser couldn't make a JPEG: send the original
                    if (blob.size <= maxBytes) {
                        return new File([blob], jpegName(file.name), { type: 'image/jpeg', lastModified: Date.now() });
                    }
                    if (q < QUALITIES.length - 1) { q++; }
                    else if (side > MIN_SIDE) { side = Math.max(MIN_SIDE, Math.round(side * 0.75)); q = 0; }
                    else { return file; } // practically unreachable: the server says it is too big
                    return attempt();
                });
            }
            return attempt();
        }, function () {
            return file;
        });
    };
})();
