(function () {
    var MAX_PHOTO_BYTES = 200 * 1024;

    window.compressPhotoFile = function (file) {
        if (!file || !file.type || file.type.indexOf("image/") !== 0 || file.size <= MAX_PHOTO_BYTES) {
            return Promise.resolve(file);
        }
        return new Promise(function (resolve, reject) {
            var image = new Image();
            var objectUrl = URL.createObjectURL(file);
            image.onload = function () {
                URL.revokeObjectURL(objectUrl);
                var canvas = document.createElement("canvas");
                var longest = Math.max(image.naturalWidth, image.naturalHeight);
                var scale = Math.min(1, 1600 / longest);
                var width = Math.max(320, Math.round(image.naturalWidth * scale));
                var height = Math.max(320, Math.round(image.naturalHeight * scale));
                var qualities = [0.85, 0.7, 0.55, 0.4, 0.3, 0.2, 0.1];
                function nextAttempt(qualityIndex) {
                    canvas.width = width;
                    canvas.height = height;
                    var context = canvas.getContext("2d");
                    context.drawImage(image, 0, 0, width, height);
                    canvas.toBlob(function (blob) {
                        if (!blob) {
                            reject(new Error("Photo compression failed"));
                            return;
                        }
                        if (blob.size <= MAX_PHOTO_BYTES) {
                            var name = (file.name || "photo").replace(/\.[^.]+$/, "") + ".jpg";
                            resolve(new File([blob], name, {type: "image/jpeg", lastModified: Date.now()}));
                            return;
                        }
                        if (qualityIndex < qualities.length - 1) {
                            nextAttempt(qualityIndex + 1);
                            return;
                        }
                        if (width > 320 && height > 320) {
                            width = Math.max(320, Math.round(width * 0.8));
                            height = Math.max(320, Math.round(height * 0.8));
                            nextAttempt(0);
                            return;
                        }
                        reject(new Error("Photo could not be compressed below 200 KB"));
                    }, "image/jpeg", qualities[qualityIndex]);
                }
                nextAttempt(0);
            };
            image.onerror = function () {
                URL.revokeObjectURL(objectUrl);
                reject(new Error("Photo could not be read"));
            };
            image.src = objectUrl;
        });
    };

    window.compressPhotoFiles = function (files) {
        return Promise.all(Array.prototype.slice.call(files || []).map(window.compressPhotoFile));
    };

    window.replaceInputFiles = function (input, files) {
        if (!input || typeof DataTransfer === "undefined") return;
        var transfer = new DataTransfer();
        files.forEach(function (file) { transfer.items.add(file); });
        input.files = transfer.files;
    };
})();
