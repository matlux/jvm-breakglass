<%@ taglib prefix="spring" uri="http://www.springframework.org/tags" %>
<html>
<head>
<link rel="stylesheet" type="text/css" href="/SpringMVC/css/mystyle.css" media="screen" />

</head>
<body>
    <div class="right">
        <img src="/SpringMVC/images/bruce.jpg" />
        <h2>Message from our president:</h2>
        Lorem ipsum dolor sit amet, consectetur adipisicing elit, sed do eiusmod tempor incididunt ut labore et dolore magna aliqua. Ut enim ad minim veniam, quis nostrud exercitation ullamco laboris nisi ut aliquip ex ea commodo consequat. Duis aute irure dolor in reprehenderit in voluptate.
        <p> May the Closure be with you!
        <p> Lots of hugs,
        <p> Bruce
    </div>
    <div class="title">
	<h1>Very Important Enterprise Application</h1>
    </div>
    <div class="left"></div>
	<h2>Report: Employees living in <spring:escapeBody htmlEscape="true">${city}</spring:escapeBody></h2>
	<h2>List : <spring:escapeBody htmlEscape="true">${empsRes}</spring:escapeBody></h2>
    </div>

</body>
</html>
